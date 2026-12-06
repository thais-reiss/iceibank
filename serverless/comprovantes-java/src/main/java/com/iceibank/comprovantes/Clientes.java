package com.iceibank.comprovantes;

import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClientBuilder;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;

import java.net.URI;

final class Clientes {

    static final String BUCKET = variavel("BUCKET", "iceibank-comprovantes");
    static final String TABELA = variavel("TABELA", "comprovantes");
    private static final String ENDPOINT = variavel("AWS_ENDPOINT_URL", "");

    private Clientes() {
    }

    static S3Client s3() {
        S3ClientBuilder builder = S3Client.builder()
                .httpClientBuilder(UrlConnectionHttpClient.builder())
                .forcePathStyle(!ENDPOINT.isBlank());
        if (!ENDPOINT.isBlank()) {
            builder.endpointOverride(URI.create(ENDPOINT));
        }
        return builder.build();
    }

    static DynamoDbClient dynamo() {
        DynamoDbClientBuilder builder = DynamoDbClient.builder()
                .httpClientBuilder(UrlConnectionHttpClient.builder());
        if (!ENDPOINT.isBlank()) {
            builder.endpointOverride(URI.create(ENDPOINT));
        }
        return builder.build();
    }

    private static String variavel(String nome, String padrao) {
        String valor = System.getenv(nome);
        return valor == null || valor.isBlank() ? padrao : valor;
    }
}
