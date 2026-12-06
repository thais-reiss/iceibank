#!/bin/sh
set -e
CONTA=000000000000
REGIAO=us-east-1

echo "Criando tópico SNS, fila SQS e a inscrição entre eles..."
awslocal sns create-topic --name iceibank-transferencias-concluidas
awslocal sqs create-queue --queue-name comprovantes
awslocal sns subscribe \
  --topic-arn arn:aws:sns:$REGIAO:$CONTA:iceibank-transferencias-concluidas \
  --protocol sqs \
  --notification-endpoint arn:aws:sqs:$REGIAO:$CONTA:comprovantes \
  --attributes RawMessageDelivery=true

echo "Criando bucket S3 e tabela DynamoDB..."
awslocal s3 mb s3://iceibank-comprovantes
awslocal dynamodb create-table \
  --table-name comprovantes \
  --attribute-definitions AttributeName=txId,AttributeType=S \
  --key-schema AttributeName=txId,KeyType=HASH \
  --billing-mode PAY_PER_REQUEST

echo "Criando o papel (IAM) e a função Lambda em Java, e ligando a fila a ela..."
awslocal iam create-role \
  --role-name lambda-role \
  --assume-role-policy-document '{"Version":"2012-10-17","Statement":[{"Effect":"Allow","Principal":{"Service":"lambda.amazonaws.com"},"Action":"sts:AssumeRole"}]}'
awslocal lambda create-function \
  --function-name gerar-comprovante \
  --runtime java21 \
  --handler com.iceibank.comprovantes.GerarComprovante::handleRequest \
  --role arn:aws:iam::$CONTA:role/lambda-role \
  --zip-file fileb:///serverless/comprovantes-java.jar \
  --timeout 30 \
  --memory-size 512 \
  --environment "Variables={BUCKET=iceibank-comprovantes,TABELA=comprovantes}"
awslocal lambda create-event-source-mapping \
  --function-name gerar-comprovante \
  --event-source-arn arn:aws:sqs:$REGIAO:$CONTA:comprovantes \
  --batch-size 5 \
  --function-response-types ReportBatchItemFailures

echo "Criando a função de consulta em Java e o API Gateway..."
awslocal lambda create-function \
  --function-name consultar-comprovante \
  --runtime java21 \
  --handler com.iceibank.comprovantes.ConsultarComprovante::handleRequest \
  --role arn:aws:iam::$CONTA:role/lambda-role \
  --zip-file fileb:///serverless/comprovantes-java.jar \
  --timeout 30 \
  --memory-size 512 \
  --environment "Variables={BUCKET=iceibank-comprovantes,TABELA=comprovantes}"
API=$(awslocal apigateway create-rest-api \
  --name iceibank-api \
  --tags '{"_custom_id_":"iceibank"}' \
  --query id --output text)
RAIZ=$(awslocal apigateway get-resources --rest-api-id $API --query 'items[0].id' --output text)
RECURSO=$(awslocal apigateway create-resource --rest-api-id $API --parent-id $RAIZ \
  --path-part comprovantes --query id --output text)
RECURSO_TX=$(awslocal apigateway create-resource --rest-api-id $API --parent-id $RECURSO \
  --path-part '{txId}' --query id --output text)
awslocal apigateway put-method --rest-api-id $API --resource-id $RECURSO_TX \
  --http-method GET --authorization-type NONE
awslocal apigateway put-integration --rest-api-id $API --resource-id $RECURSO_TX \
  --http-method GET --type AWS_PROXY --integration-http-method POST \
  --uri arn:aws:apigateway:$REGIAO:lambda:path/2015-03-31/functions/arn:aws:lambda:$REGIAO:$CONTA:function:consultar-comprovante/invocations
awslocal apigateway create-deployment --rest-api-id $API --stage-name dev
echo "API: http://localhost:4566/_aws/execute-api/$API/dev/comprovantes/{txId}"

echo "Aguardando as funções Lambda ficarem prontas..."
awslocal lambda wait function-active-v2 --function-name gerar-comprovante
awslocal lambda wait function-active-v2 --function-name consultar-comprovante

echo "Pronto."
