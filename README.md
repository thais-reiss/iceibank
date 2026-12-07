# ICEIBank

**Vídeo - Sprint 1:** https://www.youtube.com/watch?v=6BMDYmC4tvo

**Vídeo - Sprint 2:** https://www.youtube.com/watch?v=CgLPeuH_CTE 

**Vídeo - Sprint 3:** https://www.youtube.com/watch?v=fVllSdgMUBY 

**Vídeo - Sprint 4:** https://www.youtube.com/watch?v=EmPvKZnrf8A

## Contexto

O ICEIBank é um sistema bancário distribuído, composto por três agências que
funcionam como serviços independentes. Cada agência é responsável por um
conjunto de contas e disponibiliza operações como criação de conta, consulta
de saldo, depósitos, saques e transferências.

As transferências usam o protocolo Two-Phase Commit (2PC). A agência líder,
eleita pelo algoritmo de Bully, coordena cada transferência: pede à agência de
origem que reserve o valor e à agência de destino que confirme a conta, e só
decide COMMIT se as duas votarem SIM. A decisão é gravada em disco antes de ser
enviada, e as agências que caem no meio do protocolo se recuperam ao voltar.
Cada conta guarda o saldo, o valor reservado e o valor disponível.

As contas e as transações ficam gravadas em disco, de forma atômica, e cada
agência roda em um container Docker com um volume próprio. As rotas usadas
entre as agências são protegidas por um token interno, e as requisições dos
clientes são autenticadas por JWT. Cada agência mantém um relógio vetorial, e
os eventos são armazenados em arquivos JSONL, permitindo analisar a ordem e a
causalidade das operações.

Depois de cada decisão, a líder publica um evento no SNS de uma nuvem local
(LocalStack). Uma função Lambda gera o comprovante da transferência no S3 e no
DynamoDB, e outra Lambda permite consultá-lo por uma API. A publicação acontece
fora do caminho crítico: se a nuvem estiver fora do ar, a transferência
continua funcionando, apenas sem comprovante.

O RabbitMQ continua em uso para os alertas de saldo baixo. A mensageria de
transferências do Sprint 2 foi mantida no código, mas não é mais usada.

O sistema tem dois clientes: o frontend web e um app mobile em Flutter. O app
mostra a líder atual em tempo real e funciona em modo offline-first: guarda o
último saldo conhecido, enfileira operações feitas sem conexão e as sincroniza
quando a conexão volta. Na sincronização, a agência usa o relógio vetorial para
detectar se a conta mudou enquanto o app estava offline.

A pasta `agencia-java` contém o backend do projeto, e a pasta
`serverless/comprovantes-java` contém as duas Lambdas, também em Java. A pasta
`agencia` e o arquivo `docker-compose.yml` contêm o código de referência em
Node.js usado durante o desenvolvimento.

## Como rodar o sistema (Java)

### Pré-requisitos

- Docker Desktop
- Java 21 (para gerar o pacote das Lambdas e rodar os scripts de análise)
- Uma instância do RabbitMQ no CloudAMQP (plano gratuito Little Lemur) e a sua **AMQP URL**, no formato `amqps://usuario:senha@host.cloudamqp.com/vhost`
- Uma conta no LocalStack e o seu **auth token**
- Um arquivo `.env` na raiz do projeto, que não é versionado, com estas variáveis:

```
TOKEN_INTERNO=um-segredo-compartilhado-entre-as-agencias
RABBITMQ_URL=amqps://usuario:senha@host.cloudamqp.com/vhost
LOCALSTACK_AUTH_TOKEN=seu-token-do-localstack
SNS_TOPIC_ARN=arn:aws:sns:us-east-1:000000000000:iceibank-transferencias-concluidas
```

> A AMQP URL e o token do LocalStack são credenciais e não devem ser versionados.

Os comandos abaixo são para o Git Bash, a partir da raiz do projeto. O LocalStack usa a porta 4566, então o sistema em Node e o sistema em Java não devem rodar ao mesmo tempo.

### 1. Gerar o pacote das Lambdas

```bash
cd serverless/comprovantes-java
./mvnw -q package
cp target/comprovantes-java.jar ../build/
cd ../..
```

### 2. Subir as agências e a nuvem local

```bash
export MSYS_NO_PATHCONV=1
DC="docker compose -f docker-compose.java.yml"
$DC --profile nuvem up -d --build
```

Sem `--profile nuvem`, sobem apenas as três agências, sem o LocalStack.

A porta de cada agência é `4000 + OFFSET + AGENCIA_ID`, com `OFFSET` igual a 22:

| Agência | Porta |
| ------- | ----- |
| 0       | 4022  |
| 1       | 4023  |
| 2       | 4024  |

Cada agência tem um healthcheck que chama a rota pública `GET /saude`. O `docker compose ps` mostra `health: starting` enquanto a agência sobe e `healthy` quando ela está pronta para atender:

```bash
$DC ps
curl -s localhost:4022/saude
```

Na primeira subida, cada agência cria no RabbitMQ a exchange `iceibank.eventos` (topic) e as suas filas: `fila-agencia-<id>` (créditos entre agências, mantida do Sprint 2) e `fila-alertas-agencia-<id>` (alertas de saldo baixo).

### 3. Criar os recursos da nuvem local

O LocalStack perde tudo quando é reiniciado, então este passo precisa ser repetido a cada vez que ele sobe. Espere cerca de 40 segundos depois do passo anterior e rode:

```bash
$DC exec -e DISABLE_DEPRECATION_NOTICE=1 localstack sh /scripts/init-java.sh
```

O script cria o tópico SNS, a fila SQS, o bucket S3, a tabela DynamoDB, as duas Lambdas e a API, e termina com `Pronto.`.

### 4. Fazer uma transferência e consultar o comprovante

```bash
curl -s -X POST http://localhost:4022/contas -H "Content-Type: application/json" -d '{"id":0,"nomeAluno":"Ana","saldo":1000,"senha":"1234"}'
curl -s -X POST http://localhost:4023/contas -H "Content-Type: application/json" -d '{"id":1,"nomeAluno":"Maria","saldo":800,"senha":"1234"}'
TOKEN=$(curl -s -X POST http://localhost:4022/auth/login -H "Content-Type: application/json" -d '{"id":0,"senha":"1234"}' | grep -o '"token":"[^"]*' | cut -d'"' -f4)
curl -s -X POST http://localhost:4022/transferencias -H "Content-Type: application/json" -H "Authorization: Bearer $TOKEN" -d '{"idOrigem":0,"idDestino":1,"valor":100}'
```

A resposta traz o `txId` da transferência. O comprovante pode ser consultado pela API:

```bash
curl -s http://localhost:4566/_aws/execute-api/iceibank/dev/comprovantes/<txId>
```

As Lambdas em Java demoram para iniciar na primeira chamada. Logo depois de o LocalStack subir, o primeiro comprovante pode levar até um minuto e meio para aparecer, e a primeira consulta pode responder 502 ou 504. Basta esperar e repetir.

### 5. Ver as transações 2PC de cada agência

O script `Transacoes.java` mostra, para cada agência, as transações que ela coordenou e das quais participou, com o estado de cada uma:

```bash
cd agencia-java
export TOKEN_INTERNO=<o mesmo valor do .env>
java Transacoes.java
```

### 6. Simular falhas no 2PC

A variável `FALHA_2PC_<id>` derruba a agência indicada em um ponto do protocolo. Os pontos disponíveis são `participante-apos-votar`, `participante-antes-de-aplicar`, `coordenador-antes-de-decidir` e `coordenador-apos-decidir`. Por exemplo, para derrubar a líder logo depois de decidir:

```bash
FALHA_2PC_2=coordenador-apos-decidir $DC up -d agencia-2
```

Cada falha acontece uma única vez, e a agência sobe de novo sozinha. Para desligar a falha, recrie a agência sem a variável:

```bash
$DC up -d agencia-2
```

### 7. Parar o sistema

```bash
$DC --profile nuvem down
```

Para apagar também as contas e as transações gravadas, acrescente `-v`, que remove os volumes.

### 8. Analisar os logs de eventos

Cada agência grava seus eventos em `/dados/eventos-agencia-<id>.jsonl`, dentro do volume do seu container. A pasta `agencia-java` tem dois scripts que leem esses arquivos a partir da pasta `agencia-java/data`. Para copiá-los para lá:

```bash
mkdir -p agencia-java/data
for n in 0 1 2; do $DC cp agencia-$n:/dados/eventos-agencia-$n.jsonl agencia-java/data/; done
```

Os scripts rodam direto com o comando `java`, sem compilar e sem precisar das agências no ar, mas precisam ser executados **dentro da pasta `agencia-java`**, porque procuram a pasta `data` a partir dela.

**Linha do tempo causal (`MesclarLogs.java`):** imprime os eventos das 3 agências ordenados por hora, com o relógio vetorial de cada um, e lista os pares de eventos de agências diferentes que são concorrentes (nenhum vetor domina o outro).

```powershell
cd agencia-java
java MesclarLogs.java
```

Por padrão, os eventos de eleição de líder ficam de fora. Para incluir todos os eventos:

```powershell
java MesclarLogs.java --todos
```

**Histórico de liderança (`HistoricoLideranca.java`):** lista os eventos da eleição de líder (Bully) e a linha do tempo de qual agência foi líder a partir de cada momento.

```powershell
cd agencia-java
java HistoricoLideranca.java
```

## Como rodar o app mobile (Flutter)

O app fica na pasta `app_mobile` e consome a mesma API das agências Java. Ele não substitui o frontend web: é um cliente a mais.

### Pré-requisitos

- Flutter SDK instalado (`flutter doctor` sem erros críticos)
- Um emulador Android configurado
- As agências Java no ar, conforme a seção anterior

### 1. Abrir o emulador

Liste os emuladores disponíveis e abra um deles:

```bash
flutter emulators
flutter emulators --launch <id-do-emulador>
```

Espere a tela inicial do Android aparecer antes do próximo passo.

### 2. Rodar o app

```bash
cd app_mobile
flutter pub get
flutter run
```

A primeira execução demora alguns minutos, porque o Flutter prepara as ferramentas do Android.

### 3. Criar uma conta e fazer login

O app não tem tela de criação de conta. Crie a conta pelo frontend web (`frontend/criar-conta/criar-conta.html`) ou pelo terminal, na agência responsável por ela:

```bash
curl -X POST http://localhost:4023/contas -H "Content-Type: application/json" -d '{"id":1,"nomeAluno":"Aluno","saldo":100,"senha":"123"}'
```

A agência responsável é definida pelo resto da divisão do ID da conta por 3: resto 0 é a agência 0 (porta 4022), resto 1 é a agência 1 (porta 4023) e resto 2 é a agência 2 (porta 4024).

No app, informe o ID da conta e a senha. O app descobre a agência sozinho, pelo ID da conta. As contas ficam gravadas no volume de cada agência e continuam existindo quando ela é reiniciada.

### Endereço das agências

Dentro do emulador, `localhost` aponta para o próprio emulador, e não para o computador. Por isso, o app usa o endereço `10.0.2.2`, que o emulador Android reserva para chegar ao computador. O endereço e o `OFFSET` das portas ficam em `app_mobile/lib/config/config.dart`.

### O que testar no app

- **Painel de liderança:** com as 3 agências no ar, o cartão "Líder atual" mostra a agência 2. Ao derrubar a agência líder, o painel muda sozinho para a nova líder em alguns segundos. O botão "Ver histórico de líderes" abre a lista das trocas observadas pelo app.
- **Modo offline:** com o app logado, ligue o modo avião do emulador e faça um depósito. A operação entra no cartão "Operações pendentes" e o saldo aparece como provisório. Ao desligar o modo avião, o app sincroniza a operação sozinho.
- **Conflito de sincronização:** faça uma operação com o app em modo avião e, antes de reconectar, altere o saldo da mesma conta pelo frontend web. Ao reconectar, o app avisa que a operação não foi aplicada, mostra o saldo real e oferece as opções "Tentar novamente" e "Descartar".


