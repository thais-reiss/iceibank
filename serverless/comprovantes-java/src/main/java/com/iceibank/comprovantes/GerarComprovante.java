package com.iceibank.comprovantes;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.SQSBatchResponse;
import com.amazonaws.services.lambda.runtime.events.SQSEvent;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class GerarComprovante implements RequestHandler<SQSEvent, SQSBatchResponse> {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<Map<String, Object>> TIPO_MAPA = new TypeReference<>() { };
    private static final S3Client S3 = Clientes.s3();
    private static final DynamoDbClient DYNAMO = Clientes.dynamo();

    @Override
    public SQSBatchResponse handleRequest(SQSEvent evento, Context contexto) {
        List<SQSBatchResponse.BatchItemFailure> falhas = new ArrayList<>();
        for (SQSEvent.SQSMessage mensagem : evento.getRecords()) {
            try {
                processar(mensagem.getBody());
            } catch (Exception erro) {
                contexto.getLogger().log("falha ao processar " + mensagem.getMessageId() + ": " + erro);
                falhas.add(SQSBatchResponse.BatchItemFailure.builder()
                        .withItemIdentifier(mensagem.getMessageId())
                        .build());
            }
        }
        return SQSBatchResponse.builder().withBatchItemFailures(falhas).build();
    }

    private void processar(String corpo) throws Exception {
        Map<String, Object> ev = lerEvento(corpo);
        String txId = String.valueOf(ev.get("txId"));
        String emitidoEm = Instant.now().toString();

        Map<String, Object> comprovante = new LinkedHashMap<>(ev);
        comprovante.put("emitidoEm", emitidoEm);
        comprovante.put("mensagem", "COMMIT".equals(ev.get("resultado"))
                ? "Transferencia concluida."
                : "Transferencia nao realizada.");

        S3.putObject(PutObjectRequest.builder()
                        .bucket(Clientes.BUCKET)
                        .key("comprovantes/" + txId + ".json")
                        .contentType("application/json")
                        .build(),
                RequestBody.fromString(MAPPER.writeValueAsString(comprovante)));

        Map<String, AttributeValue> item = new LinkedHashMap<>();
        item.put("txId", AttributeValue.fromS(txId));
        item.put("resultado", AttributeValue.fromS(String.valueOf(ev.get("resultado"))));
        item.put("valor", AttributeValue.fromN(String.valueOf(ev.get("valor"))));
        item.put("idOrigem", AttributeValue.fromN(String.valueOf(ev.get("idOrigem"))));
        item.put("idDestino", AttributeValue.fromN(String.valueOf(ev.get("idDestino"))));
        item.put("emitidoEm", AttributeValue.fromS(emitidoEm));

        try {
            DYNAMO.putItem(PutItemRequest.builder()
                    .tableName(Clientes.TABELA)
                    .item(item)
                    .conditionExpression("attribute_not_exists(txId)")
                    .build());
        } catch (ConditionalCheckFailedException repetida) {
        }
    }

    private Map<String, Object> lerEvento(String corpo) throws Exception {
        Map<String, Object> externo = MAPPER.readValue(corpo, TIPO_MAPA);
        Object envelope = externo.get("Message");
        return envelope instanceof String texto ? MAPPER.readValue(texto, TIPO_MAPA) : externo;
    }
}
