import { S3Client, GetObjectCommand } from '@aws-sdk/client-s3';
import { DynamoDBClient } from '@aws-sdk/client-dynamodb';
import { DynamoDBDocumentClient, GetCommand } from '@aws-sdk/lib-dynamodb';

const BUCKET = process.env.BUCKET || 'iceibank-comprovantes';
const TABELA = process.env.TABELA || 'comprovantes';
const ENDPOINT = process.env.AWS_ENDPOINT_URL;

const s3 = new S3Client({ forcePathStyle: Boolean(ENDPOINT) });
const dynamo = DynamoDBDocumentClient.from(new DynamoDBClient({}));

function responder(status, corpo) {
  return {
    statusCode: status,
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(corpo),
  };
}

export async function handler(event) {
  const txId = event.pathParameters?.txId;
  if (!txId) return responder(400, { erro: 'Informe o txId.' });

  try {
    const { Item } = await dynamo.send(new GetCommand({ TableName: TABELA, Key: { txId } }));
    if (!Item) return responder(404, { erro: 'Comprovante não encontrado.', txId });

    const objeto = await s3.send(new GetObjectCommand({ Bucket: BUCKET, Key: `comprovantes/${txId}.json` }));
    const comprovante = JSON.parse(await objeto.Body.transformToString());
    return responder(200, comprovante);
  } catch (erro) {
    console.error('falha ao consultar', txId, erro);
    return responder(500, { erro: 'Falha ao consultar o comprovante.' });
  }
}
