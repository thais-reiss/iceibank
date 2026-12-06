package com.iceibank.comprovantes;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyRequestEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyResponseEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;

import java.util.LinkedHashMap;
import java.util.Map;

public class ConsultarComprovante implements RequestHandler<APIGatewayProxyRequestEvent, APIGatewayProxyResponseEvent> {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final S3Client S3 = Clientes.s3();
    private static final DynamoDbClient DYNAMO = Clientes.dynamo();

    @Override
    public APIGatewayProxyResponseEvent handleRequest(APIGatewayProxyRequestEvent pedido, Context contexto) {
        Map<String, String> parametros = pedido.getPathParameters();
        String txId = parametros == null ? null : parametros.get("txId");
        if (txId == null || txId.isBlank()) {
            return responder(400, Map.of("erro", "Informe o txId."));
        }

        try {
            Map<String, AttributeValue> item = DYNAMO.getItem(GetItemRequest.builder()
                    .tableName(Clientes.TABELA)
                    .key(Map.of("txId", AttributeValue.fromS(txId)))
                    .build()).item();
            if (item == null || item.isEmpty()) {
                Map<String, Object> corpo = new LinkedHashMap<>();
                corpo.put("erro", "Comprovante não encontrado.");
                corpo.put("txId", txId);
                return responder(404, corpo);
            }

            String comprovante = S3.getObjectAsBytes(GetObjectRequest.builder()
                    .bucket(Clientes.BUCKET)
                    .key("comprovantes/" + txId + ".json")
                    .build()).asUtf8String();
            return new APIGatewayProxyResponseEvent()
                    .withStatusCode(200)
                    .withHeaders(Map.of("Content-Type", "application/json"))
                    .withBody(comprovante);
        } catch (Exception erro) {
            contexto.getLogger().log("falha ao consultar " + txId + ": " + erro);
            return responder(500, Map.of("erro", "Falha ao consultar o comprovante."));
        }
    }

    private APIGatewayProxyResponseEvent responder(int status, Map<String, Object> corpo) {
        try {
            return new APIGatewayProxyResponseEvent()
                    .withStatusCode(status)
                    .withHeaders(Map.of("Content-Type", "application/json"))
                    .withBody(MAPPER.writeValueAsString(corpo));
        } catch (Exception erro) {
            return new APIGatewayProxyResponseEvent().withStatusCode(500);
        }
    }
}
