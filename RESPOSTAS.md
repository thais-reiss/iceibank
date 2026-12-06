# Respostas - Sprint 1

## Parte B - Relógio de Lamport e registro de eventos

**1. Por que o relógio de Lamport usa max(contador_local, timestampRecebido) + 1 ao receber uma mensagem, em vez de simplesmente adotar o timestamp recebido diretamente?**

Porque pode ter a possibilidade do timestamp recebido por um processo ser menor que seu contador local. Por exemplo, se a Agência 0 estiver no contador 8 e receber uma mensagem com timestamp 2, e adotasse esse valor, o contador dela regridiria de 8 para 2. Isso acabaria com a ordem de tudo que já tinha acontecido localmente até ali, pois os próximos eventos dessa agência ficariam com timestamps menores que eventos anteriores dela mesma. Por outro lado, se o timestamp recebido fosse maior que o local, ele não poderia ser adotado, pois o evento de recebimento precisa ter um timestamp maior que o do envio, já que receber a mensagem acontece depois de enviá-la. Assim, para garantir a causalidade o processo soma 1 ao timestamp de maior valor.

**2. Se a Agência 0 está no evento de contador 10 e recebe uma mensagem com timestamp 3 (de uma agência mais “atrasada”), qual o novo valor do contador da Agência 0? O que isso implica sobre agências que processam muitos eventos rapidamente versus agências mais lentas?**

O novo valor será 11, pois é somado 1 ao maior valor de timestamp, de acordo com max(contador_local, timestampRecebido) + 1. Isso implica que as agências mais rápidas e, consequententemente, com contadores mais altos arrastam as agências mais lentas para o futuro. O timestamp 3 da agência lenta não afeta a agência rápida, pois ela ignora o 3 e segue do 10 para o 11. Porém, se a agência rápida mandar uma mensagem com timestamp 11 para a agência lenta, a agência lenta será forçada a pular de 3 direto para 12. Isso mantém o sistema inteiro avançando no ritmo do processo mais rápido, garantindo que a causalidade não seja perdida.

## Parte D: Transferências (local, entre agências, e a limitação conhecida)

**1. No trecho agenciaDestino === idAgencia, por que a transferência local não precisa da lógica de aoEnviar()/aoReceber() do relógio de Lamport, enquanto a transferência entre agências precisa?**

As regras aoEnviar() e aoReceber() do relógio de Lamport são utilizadas quando uma mensagem é enviada de um processo para outro, pois, nesse caso, cada processo possui seu próprio relógio lógico e é necessário manter a ordem causal entre os eventos dos dois processos. Na transferência local, tanto o débito quanto o crédito acontecem dentro do mesmo processo, utilizando o mesmo relógio e sendo executados sequencialmente. Assim, não existe uma comunicação entre processos diferentes que precise da atualização do relógio por meio das regras de envio e recebimento. Por isso, nesse caso, os dois eventos são registrados apenas com eventoLocal(), mantendo a ordem natural de execução, onde primeiro ocorre o débito e depois o crédito.

**2. Reproduza a falha conhecida (tarefa 5) e observe o saldo da conta de origem depois do erro. Ele foi revertido? O que isso significa em termos de consistência do sistema bancário?**

Ele não foi revertido, realizei uma transferência no valor de 100, em uma conta que inicialmente tinha 800. Depois da transferência ter falhado, a conta tinha o saldo de 700, não retornando ao valor inicial de 800. Isso significa que o sistema não está garantindo consistência e atomicidade na transferência entre agências. Uma operação desse tipo deveria ser atômica, ou seja, todas as etapas da transferência deveriam ser concluídas com sucesso ou, caso alguma falhe, todas as alterações realizadas deveriam ser desfeitas, sem um meio-termo.

**3. Pensando à frente para o Sprint 4: cite, em alto nível, duas formas possíveis de corrigir esse problema (não precisa implementar agora, só descrever a ideia).**

Duas formas possíveis seria usando os padrões 2PC, Two-Phase Commit, ou Saga. No 2PC, em vez de a agência de origem já aplicar o débito de forma definitiva antes de saber se o destino vai conseguir creditar, o processo seria dividido em duas fases e coordenado por um coordenador. Na primeira, as agências votariam VOTE-COMMIT se estiverem prontas ou VOTE-ABORT se não puderem realizar a operação. Na segunda, se todas votarem COMMIT, o coordenador confirma a operação nas duas agências. Se alguma votar ABORT, a transferência inteira é cancelada. Assim, ou todas as operações são efetivadas ou nenhuma é, garantindo atomicidade. Já no Saga, a transferência também é dividida em etapas, mas, em vez de manter uma transação única, cada etapa possui uma operação de compensação, e não há necessidade de esperar por uma confirmação global. Por exemplo, se o débito na origem for realizado, mas o crédito no destino falhar, uma operação de compensação faria o estorno do valor debitado. Dessa forma, caso alguma etapa falhe, as operações anteriores são desfeitas para que o sistema volte a um estado consistente.

## Parte E - Linha do tempo unificada

### Seção 10.2 - tópico 3

**Para esse par de eventos empatados: eles são realmente causalmente relacionados (um influenciou o outro) ou são concorrentes (aconteceram de forma independente)? Compare também com o campo horaParede de cada um - a ordem por hora de parede bate com a ordem por Lamport?**

Encontrei vários eventos com o mesmo valor de timestampLamport, vindos de agências diferentes. Um par que encontrei foi o criar conta na agência 0 e o criar conta na agência 1. Também encontrei um trio, que foi um evento de depósito na agência 0, outro na agência 1 e outro na agência 2, todos com o mesmo lamport igual a 2. Entre si, esses eventos em agências diferentes ocorreram de forma independente, não tendo nenhuma relação causal. A ordem em que esses eventos específicos aparecem no terminal está batendo com a hora parede, os eventos que tem um valor de hora parede maior estão abaixo dos que tem um valor menor, mas o relógio de Lamport é igual para todos, dando a entender que aconteceram ao mesmo tempo. 

### Seção 10.3 - Perguntas

**1. O relógio de Lamport garante que, se A aconteceu antes de B causalmente, timestamp(A) < timestamp(B). Ele não garante a volta. O que isso significa na prática quando você vê dois eventos com timestamps diferentes na linha do tempo, mas sem saber se um realmente influenciou o outro?**

Significa que, se um evento causou outro, o evento causador terá um timestamp menor que o evento causado. Porém, não posso afirmar que um evento causou outro apenas porque seu timestamp é menor. No log que postei, acontecem os dois casos. Em um deles, existe causalidade real, que é a transferência entre uma conta da agência 0 e outra da agência 1. Nesse caso, o débito na agência 0 causou o crédito remoto na agência 1, e o timestamp do débito é menor que o timestamp do crédito. Já no outro caso, não existe causalidade entre os eventos. Por exemplo, a criação de uma conta na agência 2 possui um timestamp menor que o depósito realizado na agência 0, mas isso não significa que a criação da conta causou o depósito. Os dois eventos apenas possuem uma ordem determinada pelos timestamps, sem que exista necessariamente uma relação causal entre eles.

**2.Baseado no que você observou no passo 3 da tarefa: o relógio de Lamport, sozinho, seria suficiente para um sistema que precisa distinguir com certeza “A e B são concorrentes” de “A aconteceu antes de B”? Por que isso motiva o relógio vetorial do Sprint 2?**

Ele não seria suficiente, porque só pelos timestamps não dá pra afirmar que um evento causou outro. Porque o relógio vetorial consegue, sozinho, demonstrar se um evento causou outro ou se eles são concorrentes. O que permite isso é que, nesse padrão, cada processo guarda um vetor com um contador para cada processo do sistema. Assim, o vetor registra o que aquele processo já realizou ou recebeu de cada outro processo. Ao comparar os vetores de dois eventos, é possível determinar se existe uma relação de causalidade ou se os eventos são concorrentes. 

## Parte F - Autenticação (JWT)

### Seção 11.1 

- **Um endpoint de login (ex.: POST /auth/login) que recebe credenciais e, se válidas, retorna um token JWT. O formato das credenciais (usuário e senha, id de conta e senha, ou outro modelo) é decisão sua - documente e justifique a escolha em RESPOSTAS.md.**

Eu escolhi usar o formato id da conta e senha porque usar o id da conta como identificador principal permite encontrar os dados de forma direta e rápida na memória, usando estado.getContas().get(id) no AuthController. Isso evita passos extras, como ter que buscar um usuário pelo e-mail ou nome para só depois achar a sua conta. Assim, o código do sistema fica mais simples e o token gerado já fica ligado direto à conta que fará as transações financeiras.

- **Pense e decida: essa chamada interna, agência-a-agência, deveria carregar um token igual às chamadas vindas do frontend, ou é aceitável tratá-la de forma diferente? Justifique sua decisão em RESPOSTAS.md.**

Não é necessário utilizar o mesmo token das chamadas vindas do frontend, pois o token enviado pelo frontend é um JWT usado para autenticar o usuário, identificando qual conta está realizando a operação. Já a comunicação entre agências ocorre entre serviços do sistema, e não diretamente entre um usuário e a aplicação. Por isso, é aceitável tratar essa comunicação de forma diferente, porém ela não deve ficar sem autenticação, pois isso permitiria que requisições externas tentassem se passar por outra agência. Assim,para proteger essa comunicação, eu implementei um token interno compartilhado entre as agências, enviado no cabeçalho das requisições agência-a-agência. Isso mantém a comunicação interna protegida sem misturar a autenticação do usuário com a autenticação entre serviços.

### Seção 11.2 - Perguntas

**1. Qual a diferença entre autenticação e autorização? Sua implementação verifica só uma das duas, ou as duas? Por exemplo: um usuário autenticado consegue sacar de uma conta que não é dele, na sua implementação atual?**

Autenticação é o processo de verificar a identidade do usuário, por exemplo, validando se o token JWT é válido. Autorização é verificar se esse usuário autenticado possui permissão para realizar determinada ação ou acessar determinado recurso. Na minha implementação são verificadas as duas. O sistema primeiro autentica o usuário por meio do token e em cada método do controller de contas é verificado se ele é o dono da conta que ele quer acessar. Assim, um usuário autenticado não consegue sacar, depositar ou consultar o saldo de uma conta que não pertence a ele, pois a implementação verifica se a conta está associada ao usuário autenticado.

**2. Por que o servidor não precisa consultar um banco de dados para validar a assinatura de um JWT a cada requisição? O que isso implica sobre escalabilidade, comparado a guardar sessões em memória no servidor?**

Porque o token possui as informações do usuário e uma assinatura que pode ser validada usando a chave secreta. No meu código, isso acontece na classe JwtUtil, no método validarTokenEExtrairId(), que verifica a assinatura do token e extrai o ID da conta. Na classe JwtFilter, o token é recebido e essa validação é feita antes de liberar a requisição. Isso facilita a escalabilidade, porque o servidor não precisa gastar memória guardando a sessão de cada pessoa que está logada, ficando mais leve e rápido. Além disso, se for preciso colocar novos servidores no ar para aguentar muitos acessos, qualquer um deles consegue validar o token na mesma hora só usando a chave secreta, sem precisar ficar sincronizando dados ou dependendo de um banco central.

**3. O que aconteceria com a segurança do sistema se a chave secreta usada para assinar o JWT vazasse?**

Se a chave secreta usada para assinar o JWT vazasse, a segurança do sistema seria comprometida. Uma pessoa que tivesse essa chave poderia criar novos tokens com assinaturas válidas e se passar por outras contas, alterando o ID da conta no token. Se isso acontecesse, seria necessário trocar a chave secreta e invalidar os tokens antigos para recuperar a segurança do sistema.

## Parte G - FrontEnd

**1. Como o frontend “lembra” de reenviar o token em cada requisição depois do login? Descreva, em alto nível, o mecanismo que você implementou.**

Ao realizar o login, o token retornado é armazenado no LocalStorage. Na tela de painel, o JavaScript pega o token da LocalStorage e armazena ele em uma variável, passando ele em cada requisição que exige o token. 

**2. Se o token expirar enquanto alguém está usando o frontend no meio de uma operação, o que acontece na sua implementação? A interface avisa a pessoa usuária, ou ela só vê um erro genérico?**

A interface avisa o usuário por meio de um alert e rediciona ele para a tela de login, para que ele faça o login novamente.

**3.Esta unidade da disciplina trata de arquitetura MVC. No seu frontend, onde fica o “M” (Model), o “V” (View) e o “C” (Controller)? Eles existem de forma clara na sua implementação, ou o código ficou mais misturado do que o padrão sugere?**

O View está principalmente nos arquivos HTML, pois eles são responsáveis pela interface que o usuário visualiza. O Controller está nos arquivos JavaScript, que recebem as ações do usuário, fazem as requisições para a API e controlam o que acontece depois das respostas. Já o Model não existe de forma tão clara no frontend. Os objetos JavaScript criados para enviar e receber dados, como o objeto corpo no cadastro e os objetos de conta retornados pela API, representam os dados do sistema, mas não existe uma classe ou arquivo específico responsável pelo Model. O modelo de fato está mais presente no backend, por meio da classe de modelo, que é ContaModel. Portanto, meu código segue parcialmente a ideia do MVC, onde o HTML representa a View, os arquivos JavaScript funcionam como Controllers e os dados recebidos e enviados pela API representam parcialmente o Model.

## Funcionalidade adicional 

Não é permitido saque superior a 2000 por operação.

## Link do vídeo: https://www.youtube.com/watch?v=6BMDYmC4tvo

---

# Respostas - Sprint 2

## Parte B

**1. Com 3 agências, o vetor tem 3 posições. Se o sistema crescesse para 10 agências, o que aconteceria com o tamanho de cada vetor anexado a cada mensagem? Isso é um problema? Por quê (ou por que não)?**

O vetor cresceria proporcionalmente o número de agências, passando a ter 10 posições. Isso é um problema, pois prejudicaria a escalabilidade do sistema. Com muitas agências, a maior parte das posições seria zero e irrelevante para a mensagem em questão, consumindo banda e espaço desnecessários. Além disso, o relógio vetorial exige saber de antemão quantos processos existem, de forma que se uma agência nova entrasse depois, todas as outras precisariam redimensionar seus vetores.

**2. Dado V1 = [3, 1, 0] e V2 = [3, 2, 0]: qual evento aconteceu primeiro, ou eles são concorrentes? Justifique comparando posição a posição.**

V1 aconteceu primeiro, porque todas as suas posições são menores ou iguais às de V2, com pelo menos uma estritamente menor, no caso a segunda posição.

**3. Dado V1 = [3, 1, 0] e V2 = [1, 3, 0]: qual evento aconteceu primeiro, ou eles são concorrentes? Justifique.**

São concorrentes, porque V1 é maior na primeira posição, V2 é maior na segunda, e na terceira são iguais. Como nenhum vetor domina o outro em todas as posições, não há relação de causa e efeito entre eles.

---

## Parte C

**1. No passo 4 da tarefa, o que aconteceu exatamente quando a Agência 1 voltou? Se a mensagem "sumiu" (não foi aplicada), isso foi porque a mensageria falhou, ou por outro motivo? Explique com base no que você observou no log.**

Eu derrubei a Agência 0 e enviei uma transferência com ela fora do ar. Quando ela voltou, o log mostrou CREDITO_REMOTO_FALHOU, com o motivo "conta nao encontrada". A mensagem não sumiu por causa da mensageria, ela foi entregue corretamente assim que a agência voltou ao ar, o que prova que o RabbitMQ reteve a mensagem na fila durante toda a queda. A falha foi devido as contas da agência serem guardadas em memória (new Map()), e esse mapa é recriado do zero toda vez que o processo reinicia, sem nenhum mecanismo que reconstrua as contas a partir do log de eventos. Então a mensagem chegou certa, mas não havia mais conta nenhuma para aplicar o crédito.

**2. Compare esse comportamento com o do Sprint 1 (chamada REST direta): o que melhorou com a mensageria, e o que continua sendo um problema em aberto (dica: pense na diferença entre "a mensagem não se perde" e "o sistema está correto")?**

O que melhorou em relação a Sprint 1 foi que lá, se a agência de destino estivesse fora do ar no instante exato da chamada HTTP, a chamada falhava na hora e a mensagem desaparecia de vez, sem nenhum registro do que deveria ter acontecido. Com o RabbitMQ isso não acontece mais, porque a mensagem fica na fila até alguém vir buscar, pois a entrega não depende mais do destino estar disponível no momento exato do envio. O que continua em aberto é que, apesar da mensagem ter chegado, o crédito não foi aplicado, e o valor debitado da origem ficou sem destino, a mesma inconsistência da Sprint 1. A diferença é que agora existe um registro em log do que aconteceu, mas não existe nenhum mecanismo que desfaça o débito na origem ou tente a entrega de novo. 

**3. O consumidor de mensagens (assinar) processa créditos sem passar por nenhuma verificação de token JWT. Isso é um problema de segurança? Por que sim, ou por que não - pense em quem consegue publicar uma mensagem na exchange do RabbitMQ hoje, no seu ambiente de desenvolvimento.**

Sim, é um problema de segurança, porque o consumidor da fila processa qualquer mensagem que chegue, sem checar quem a publicou. Isso significa que qualquer um com a URL AMQP da minha instância CloudAMQP conseguiria se conectar direto ao RabbitMQ e publicar uma mensagem com a routing key agencia.X.creditar, inventando valor e conta, sem nunca ter feito login em nenhuma agência.

---

## Parte D

**1. No Sprint 1, o relógio de Lamport não permitia essa análise (dois timestamps diferentes não davam certeza sobre concorrência). O que exatamente, no relógio vetorial, torna possível essa comparação confiável?**

O fato de que ele guarda um timestamp por processo, em vez de um único número. Isso possibilita comparar vetor por vetor, posição por posição. Se um vetor domina o outro em todas as posições, existe uma cadeia de causa e efeito entre os eventos, porque, pela regra do aoReceber, quem recebeu uma mensagem absorve o conhecimento que o remetente tinha sobre todas as agências até aquele momento. Se nenhum vetor domina o outro, isso prova que nenhum dos dois eventos sabia da existência do outro, indicando uma ausência de relação causal que o Lamport não conseguia garantir, porque com um número só, dois timestamps diferentes não garantiam relação de causa e efeito.

**2. Encontre, no seu próprio teste, um par de eventos que o script classificou como concorrente. Faz sentido, olhando para o que cada evento representa? Explique por que eles realmente não têm relação de causa e efeito entre si.**

No meu teste, um par classificado como concorrente foi a criação da conta na Agência 0 (vetor [1,0,0]) e a criação da conta na Agência 1 (vetor [0,1,0]). Isso faz sentido, porque comparando posição por posição, a Agência 0 tem valor maior na primeira posição (1 contra 0), e a Agência 1 tem valor maior na segunda (1 contra 0). Assim, nenhum vetor domina o outro em todas as posições, então, pela regra de comparação, são concorrentes. Isso reflete exatamente o que aconteceu na prática, pois as duas contas foram criadas de forma totalmente independente, sem nenhuma mensagem trocada entre as agências até aquele momento.

**3. O algoritmo de comparação de vetores neste script é O(n²) no número de eventos (compara todos os pares). Isso seria um problema em um sistema real com milhões de eventos? O que se poderia fazer para tornar essa análise mais escalável?**

Sim, seria um problema, pois O(n²) significa que, quando o número de eventos dobra, o número de comparações aumenta quatro vezes. Para tornar o sistema escalável, uma opção seria limitar as comparações a uma janela de tempo relevante, comparando cada evento apenas com eventos recentes. Assim, eventos muito antigos não precisariam ser comparados novamente, reduzindo bastante o número de comparações. Outra opção seria fazer o processamento de forma incremental, armazenando os resultados das comparações que já foram realizadas. Dessa forma, quando novos eventos chegassem, o sistema compararia apenas esses novos eventos com os eventos antigos necessários, sem precisar analisar todo o histórico novamente.

## Funcionalidade Adicional

**Notificação de saldo baixo.** Quando uma operação deixa o saldo de uma conta abaixo de R$ 50,00, o sistema avisa o cliente no painel e publica um alerta no RabbitMQ.

**Como funciona:**

1. As operações que reduzem o saldo (saque e transferência) verificam o saldo da conta depois de aplicadas. A regra e o limite de R$ 50,00 ficam em um único lugar, na classe `AlertaSaldoBaixo`.
2. Se o saldo ficou abaixo do limite, a agência publica uma mensagem na exchange `iceibank.eventos` com a routing key `alertas.saldo-baixo`. A mensagem leva o id da conta, o saldo atual e o vetor do relógio vetorial (gerado com `aoEnviar`).
3. Cada agência tem a sua própria fila de alertas (`fila-alertas-agencia-<id>`), ligada a essa mesma routing key. Por isso, uma única publicação é entregue às três agências (Publish/Subscribe, um para muitos). Preferi fazer dessa forma porque, se o alerta fosse somente para a agência dona da conta, ela estaria enviando a mensagem para si mesma e não haveria necessidade de usar o RabbitMQ, bastaria registrar em log. Uma limitação dessa escolha é que, no estado atual do sistema, as outras duas agências apenas registram o alerta no log. Porém, essa escolha permite acrescentar um novo assinante sem alterar o código de quem publica.
4. O consumidor `ConsumidorAlertas` de cada agência executa o `aoReceber` do relógio vetorial e registra no log um evento `ALERTA_SALDO_BAIXO`. Após fechar o alerta, o saldo é atualizado na tela.
5. As respostas de depósito, saque e transferência passaram a trazer o campo `saldoBaixo` (`true` ou `false`). O front lê esse campo e, quando é `true`, mostra um `alert` com a mensagem "Atenção: seu saldo está baixo." depois do alerta de sucesso da operação. O depósito apenas informa o campo, sem publicar alerta, porque só aumenta o saldo.

# Respostas Sprint 3

## Parte A

**1. Por que o algoritmo de Bully sempre elege o processo de maior ID, e não o de menor? O resultado seria diferente (mas ainda assim correto) se a regra fosse invertida?**

Ele elege o processo de maior ID por convenção, pois o que importa para o algoritmo funcionar é que todas as agências usem o mesmo critério e que esse critério nunca gere empate, o que é garantido porque cada agência tem um ID único (0, 1 e 2). Se a regra fosse invertida, a eleição continuaria correta, pois cada agência mandaria mensagens de eleição para as de ID menor, e a líder seria a agência 0, que é a de menor ID entre as ativas. O resultado seria diferente, mas igualmente válido, já que todas as agências chegariam ao mesmo consenso. 

**2. No passo 4 da tarefa, você deve ter visto mais de uma agência declarar TORNOU_LIDER durante a subida, antes de convergir. Isso é um bug, ou um comportamento esperado do algoritmo? Justifique com base no que você observou nos logs.**

Não é um bug, é um comportamento esperado. No meu teste, as agências não subiram exatamente ao mesmo tempo. Eu subi a agência 0 primeiro e, como as agências 1 e 2 ainda estavam fora do ar, ninguém respondeu à sua eleição e ela se declarou líder (TORNOU_LIDER). Em seguida, eu subi a agência 1, que não obteve resposta da agência 2 e, assim, se declarou líder, avisando a agência 0, que registrou LIDER_ANUNCIADO com liderId: 1. Por fim, eu subi a agência 2 e, como não existe agência com ID maior, ela se declarou líder e anunciou isso às outras duas, que passaram a registrar liderId: 2. Cada TORNOU_LIDER foi uma decisão correta com a informação que a agência tinha naquele momento. Assim, o algoritmo de Bully não garante que a primeira decisão seja definitiva, e sim que o sistema converge para a agência de maior ID entre as ativas, e foi isso que aconteceu: no fim, as três responderam liderAtual: 2.

**3.O endpoint /bully/eleicao não tem nenhuma autenticação. Qualquer processo que descubra a URL de uma agência pode disparar uma eleição nela. Isso é um problema de segurança real para este projeto? Por quê, ou por que não?**

No estado atual do projeto, o risco é baixo, porque as agências rodam apenas no meu computador e a líder ainda é só informativa, sem nenhuma operação bancária dependendo dela. No máximo, alguém conseguiria forçar novas eleições repetidamente, poluindo os logs e sobrecarregando as agências, mas a agência 2 continuaria vencendo. O problema é real, porém, porque o /bully/coordenador também não tem autenticação, o que permitiria anunciar uma líder falsa. Isso se tornará grave na Sprint 4, quando a líder passar a coordenar as transações distribuídas. 

## Parte B

**1. O que aconteceria se o intervalo do heartbeat (intervaloMs) fosse muito curto (ex.: 100ms)? E se fosse muito longo (ex.: 60 segundos)? Pense no trade-off entre detectar falhas rápido e sobrecarregar a rede com verificações.**

Se o intervalo fosse muito curto, como 100ms, a queda da agência líder seria detectada quase imediatamente, mas cada agência que não é a líder faria 10 requisições por segundo, e a líder receberia 20 requisições por segundo, o que aumentaria muito o tráfego na rede e a carga sobre ela. Já com um intervalo muito longo, como 60 segundos, o tráfego seria menor, mas o sistema poderia ficar até um minuto sem perceber que a líder caiu, com as agências acreditando em uma líder que não existe mais. Assim, intervalo ideal é um equilíbrio entre detectar falhas rapidamente e não sobrecarregar a rede.

**2. No passo 6 da tarefa, a agência que você derrubou e subiu de novo pode, dependendo do ID dela, "tomar" a liderança de volta mesmo que a eleição atual estivesse funcionando bem. Isso é desejável? Que problema prático isso pode causar em um sistema real (pense em uma troca de liderança acontecendo bem no meio de uma operação importante)?**

Se a liderança estivesse funcionando bem isso não seria desejável, pois geraria uma nova rodada de eleições e uma troca de mensagens desnecessária. Além disso, trocar de líder no meio de uma operação importante pode prejudicá-la, pois a nova líder não saberia em que etapa a transação estava e as demais agências poderiam ficar esperando uma confirmação da líder antiga que nunca chegaria, deixando a transação travada ou inconsistente. Também tem o caso da agência de maior ID ter alguma instabilidade e ficar caindo e voltando várias vezes, isso faria a liderança ficar trocando o tempo todo, deixando o sistema instável. 

**3. O TIMEOUT_MS de 1 segundo é usado tanto para detectar uma agência fora do ar quanto para decidir se alguém respondeu a uma eleição. O que aconteceria se a rede estivesse genuinamente lenta (não a agência fora do ar, só uma resposta demorada) e isso ultrapassasse 1 segundo?**

Se uma mensagem demora a chegar em uma das agências, elas não tem como saber se a outra agência falhou ou se foi uma lentidão da rede. Assim, se a resposta da líder demorasse mais de 1 segundo, as outras agências iriam concluir que ela caiu e iniciariam uma nova eleição, mesmo se a líder estivesse ativa. Por esse mesmo motivo, se a resposta a uma eleição de uma agência de maior ID demorasse, a agência de menor ID iria se declarar líder enquanto a líder verdadeira continuasse funcionando. Assim, o sistema poderia ter 2 agências se considerando líderes ao mesmo tempo. 

## Parte C

**1. Observando a saída do script, quantas vezes a liderança mudou de mãos durante a "tempestade" de eleições da subida inicial (Parte A), antes de estabilizar? Isso tem algum custo real para o sistema (rede, tempo), mesmo não afetando o resultado final?**

Na subida inicial a liderança mudou de mãos duas vezes. Primeiro a agência 0 se declarou a líder, depois que subi a agência 1 ela se declarou a líder e, por fim, quando subi a agência 2 ela se declarou a líder. Assim, a liderança foi da 0 para 1 e depois da 1 para a 2, totalizando duas trocas de liderança. Sim, isso tem custo para o sistema, pois na rede cada agência que se declarou líder enviou mensagens de coordenador às outras, e essas mensagens logo se tornaram inúteis. No tempo, cada tentativa de contato com uma agência fora do ar pode esperar até o timeout de 1 segundo, e, enquanto a liderança não estabiliza, as agências podem discordar sobre quem é a líder, causando lentidão e inconsistências no sistema.

## Parte D

**1. Como o app decide com que frequência consultar /bully/lider? Que trade-off você considerou ao escolher esse intervalo (resposta rápida a mudanças vs. consumo de bateria/rede do celular)?**

Em um intervalo fixo de 3 segundos, usando um temporizador. Escolhi esse valor por ser o mesmo intervalo do heartbeat das agências e como elas levam até 3 segundos para perceber a queda da líder, consultar com mais frequência do que isso não traria uma informação mais atualizada, só mais requisições. O custo é que cada consulta usa rede e bateria do celular, e um intervalo curto mantém o rádio do aparelho sempre ativo. Para reduzir esse custo, o app pausa as consultas quando vai para segundo plano e só retoma quando volta a ser aberto. Além disso, ele não inicia uma nova consulta enquanto a anterior não terminou, o que evita acúmulo de requisições quando a rede está lenta.

**2. Se, num momento de transição, você consultasse duas agências diferentes e elas respondessem líderes diferentes (uma ainda não sabe da nova eleição), como seu app se comporta? Isso é um problema real, ou se resolve sozinho na próxima consulta?**

O app consulta uma agência por vez e mostra o que ela respondeu, indicando a origem e o horário da informação. Por isso, se a agência consultada ainda não souber da nova eleição, o painel pode mostrar a líder antiga por alguns segundos, ou "Eleição em andamento" se ela não conhecer nenhuma líder. Isso não é um problema real neste sprint, porque se resolve sozinho, pois o heartbeat faz as agências convergirem em poucos segundos, e a consulta seguinte do app, 3 segundos depois, já traz a resposta correta. 

**3. Compare a arquitetura do app Flutter com a do frontend web do Sprint 1: o que foi reaproveitável (conceitos, não necessariamente código) e o que precisou ser pensado de forma diferente por ser uma plataforma mobile?**

O que foi reaproveitado é que o app consome a mesma API REST, com as mesmas rotas, e usa o mesmo fluxo de autenticação do frontend, enviando o token JWT no cabeçalho das requisições. Também mantive a ideia de centralizar as chamadas em um único ponto, como a função chamarApi do painel web, além do fluxo das telas e da identidade visual.

O que mudou foi principalmente a rede. No emulador, localhost aponta para o próprio celular, então o app usa o endereço 10.0.2.2, e foi preciso liberar o acesso à internet e o uso de http no Android. Além disso, como a conexão de um celular é menos estável, cada requisição tem um tempo limite. O token fica na memória do app, em vez do localStorage, e a agência é descoberta pelo número da conta, sem precisar escolhê-la em uma lista, achei melhor assim por conta da tela ser menor no mobile. Por fim, o app faz consultas periódicas para o painel de liderança e as pausa quando vai para segundo plano, para não gastar bateria, uma preocupação que o site não tem.

## Parte E

**1. Por que a agência compara o vetor inteiro, e não só verifica se o saldo da conta mudou? O que a comparação de vetores detecta que uma simples comparação de saldo não detectaria?**

Porque o saldo é apenas um valor e pode voltar a ser igual mesmo depois de várias mudanças. Por exemplo, enquanto o app estava offline, se a conta recebesse um depósito de R$ 50 e depois um saque de R$ 50, o saldo final seria o mesmo de antes, e uma comparação de saldo concluiria que nada aconteceu. O vetor não tem esse problema, porque ele conta eventos e só avança. Assim, qualquer mudança desde a última leitura do app fica registrada. Além disso, o vetor também registra o que a agência ficou sabendo de outras agências, como um crédito recebido de uma transferência.

**2. Neste exemplo, qualquer mudança no vetor da agência (mesmo em uma operação de outra conta, que nada tem a ver com a sua) é tratada como conflito. Isso é uma simplificação - explique por que ela existe (lembre-se de que o vetor é por agência, não por conta) e o que seria necessário para tornar a detecção mais precisa, por conta.**

A simplificação existe porque o relógio vetorial é mantido por agência, e não por conta. Por isso, um depósito em outra conta da mesma agência, ou uma eleição, faz o vetor avançar e é tratado como conflito, mesmo sem ter alterado a conta que o app está sincronizando. No estado atual, comparando apenas o vetor da agência, não é possível saber em qual conta a mudança aconteceu. Para tornar a detecção mais precisa, seria necessário guardar uma versão por conta, por exemplo, cada conta armazenaria o vetor do último evento que a alterou. 

**3. Quando a sincronização é recusada (409), a agência devolve o estado atual da conta. O que o app deveria fazer com essa informação - descartar a operação pendente, tentar de novo automaticamente, ou perguntar à pessoa usuária? Justifique sua escolha de design na Parte F.**

O app deveria perguntar à pessoa, porque descartar a operação automaticamente faria um depósito ou saque desaparecer sem que a pessoa decidisse isso. Além disso, tentar de novo automaticamente também é arriscado em um aplicativo bancário, porque a operação foi decidida com base em um saldo que pode já não ser o atual, dessa forma, um saque pensado para um saldo seria reaplicado sobre outro, sem a pessoa saber. Por isso, na Parte F, quando a sincronização é recusada, o app avisa que a operação não pôde ser aplicada automaticamente, atualiza a tela com o saldo real devolvido pela agência e deixa a pessoa escolher entre tentar novamente, agora com o estado atual da conta, ou descartar a operação

## Parte F

**1. Qual biblioteca de armazenamento local você escolheu, e por quê? Quais alternativas você considerou?**

Eu escolhi o sqflite, um banco de dados SQLite dentro do próprio celular, porque os dados do app se organizam naturalmente em tabelas. Uma guarda o último saldo e o último vetor conhecidos de cada conta, e a outra guarda a fila de operações pendentes, com a situação de cada uma. Também considerei as outras duas alternativas mencionadas no roteiro, o Hive e o Drift. Mas pesquisando sobre elas, vi que o Hive guarda dados como chave e valor, o que exigiria controlar a fila manualmente no código, enquanto o Drift exige uma configuração maior. Assim, dentre as opções achei melhor o sqflite.

**2. Na tarefa 5, o que exatamente aconteceu na tela do app quando a sincronização foi recusada? Descreva o comportamento que você implementou e explique por que escolheu essa abordagem em vez de outra.**

 Apareceu uma janela avisando que a conta foi alterada enquanto o app estava sem conexão, com o saldo real devolvido pela agência, e o cartão de saldo passou a mostrar esse saldo real em vez do provisório. A operação continuou no cartão "Operações pendentes", marcada como conflito, com os botões "Tentar novamente", que reenvia a operação com o vetor atual da conta, e "Descartar", que a remove sem enviar nada. Escolhi essa abordagem porque  descartar sozinho faria um depósito desaparecer sem a pessoa saber, e reenviar sozinho aplicaria uma operação sobre um estado que ela não viu. Assim, a decisão sobre o dinheiro continua sendo da pessoa.

**3. UI otimista significa mostrar o resultado esperado antes de ter certeza de que ele vai acontecer. Que risco isso traz para um aplicativo bancário, especificamente? Como seu design tenta reduzir esse risco?**

O risco é a pessoa tomar decisões com base em um saldo que ainda não é real. Se o app mostra o valor de um depósito feito offline como se já estivesse na conta, a pessoa pode contar com esse dinheiro, e a operação ainda pode ser recusada ou entrar em conflito na sincronização. Para reduzir esse risco, no meu design o saldo otimista nunca aparece como definitivo. Assim, enquanto há operações pendentes, o título muda para "Saldo provisório" e a tela mostra junto o saldo confirmado pela agência, além de listar as operações pendentes em uma seção própria. O app também recusa um saque ou transferência offline maior que o saldo provisório. Por fim, se a conta mudou enquanto o app estava offline, a agência recusa a sincronização, e o app substitui o saldo provisório pelo saldo real e pede uma decisão da pessoa.

## Funcionalidade adicional

**Histórico de Líderes**

A funcionalidade adicional que eu escolhi foi mostrar as trocas de liderança. 

O app já consulta o /bully/lider a cada 3 segundos para o painel de liderança. A cada resposta, ele compara a líder informada com a última líder conhecida.
Se a líder mudou, o app registra a troca em uma lista, com a líder anterior, a nova líder e o horário em que a mudança foi observada.
O painel da tela principal ganhou o botão "Ver histórico de líderes", que abre uma tela com a líder atual e a lista de trocas, da mais recente para a mais antiga. Essa tela se atualiza sozinha quando uma nova troca acontece.
Uma limitação dessa escolha é que o histórico reflete apenas o que o app observou enquanto estava aberto, porque ele fica em memória, recomeça quando o app é fechado e não registra trocas que aconteceram com o app em segundo plano.

# Respostas Sprint 4

## Parte A

**1. Por que o arquivo é gravado em um temporário e depois renomeado, em vez de sobrescrever o arquivo definitivo diretamente? O que poderia ficar no disco se a agência caísse no meio de uma escrita direta?**

Porque, ao abrir o arquivo para escrita, o conteúdo antigo é apagado antes de o novo ser gravado. Se a agência caísse no meio da escrita, o disco ficaria com um arquivo vazio ou com um JSON pela metade, e na próxima vez que ela subisse ela não conseguiria carregar as contas nem as transações. Com o temporário, o arquivo definitivo continua intacto durante a escrita. O fsync garante que os dados foram para o disco, e o rename, que é atômico, troca as versões de uma vez só. Assim, o arquivo sempre tem a versão antiga inteira ou a nova inteira. 

**2. Se você removesse o volume do docker-compose.yml e recriasse os containers (docker compose down seguido de up), o que aconteceria com as contas? E se, no meio de uma transação 2PC, um participante perdesse o disco dessa forma: o que ele "esqueceria" e que problema isso causaria ao protocolo?**

As contas seriam perdidas, porque o arquivo de estado ficaria no disco do próprio container, e o down remove os containers. No up, os containers novos subiriam vazios. Assim, no meio de um 2PC, o participante que votou SIM esqueceria a reserva e o próprio voto. Se o coordenador decidisse COMMIT, a agência do débito não teria mais o dinheiro reservado, mas a outra agência aplicaria o crédito. O resultado seria dinheiro creditado sem ter sido debitado, a inconsistência que o 2PC deve impedir.

**3. O relógio vetorial (Sprint 2) não foi persistido: ao reiniciar, a agência volta a contar de [0,0,0]. Isso pode violar a causalidade registrada nos logs? Descreva um cenário concreto e proponha uma correção simples.**

Sim, porque se a agência 0 registrou um depósito com [5,0,0] e depois reiniciou, o primeiro evento após o reinício é registrado com [1,0,0]. Como [1,0,0] é menor que [5,0,0], o log indica que esse evento aconteceu antes do depósito, quando na verdade aconteceu depois. Uma correção simples seria ao iniciar, ler o último evento do próprio log e continuar o relógio a partir dele. Para isso funcionar em containers, o log também precisaria ficar no volume.

**4. O token interno é um segredo compartilhado: qualquer agência (ou quem o descobrir) pode chamar qualquer rota interna de qualquer outra. Quais são os limites dessa proteção? O que seria mais robusto (ex.: TLS mútuo, rede privada)?**

Nesse caso, o token está provando apenas que chama conhece o segredo,e não qual agência está chamando. Assim uma agência pode se passar por outra, anunciando a si mesma como coordenadora ou enviando uma decisão de 2PC como se fosse a líder, por exemplo. Além disso, ele viaja por HTTP sem criptografia e pode ser lido na rede, e nunca expira, o que é arriscado porque se alguém descobrir o segredo consegue chamar todas as rotas internas. Seria mais robusto usar TLS mútuo, em que cada agência tem seu próprio certificado, a comunicação é criptografada e cada lado comprova sua identidade.

## Parte B

**1. Por que o participante grava a promessa em disco antes de responder SIM? Descreva o que poderia dar errado se gravasse depois.**

Porque se o participante respondesse SIM antes de gravar e caísse logo em seguida, o coordenador receberia o SIM e poderia decidir COMMIT, mas o participante voltaria sem nenhum registro da transação nem da reserva. Assim, esse participante não realizaria o débito enquanto a outra agência realizaria o crédito, resultando em uma inconsistência. Além disso, sem a reserva, o dinheiro prometido poderia ser gasto em outro saque.

**2. O que significa a operação ser idempotente aqui? Por que a rede torna isso obrigatório, e não opcional?**

Significa que não faz diferença receber a mesma mensagem uma ou várias vezes, o resultado permanece o mesmo. No teste que eu fiz, enviei o preparar duas vezes e a reserva continuou 100, e não 200. Enviei o COMMIT duas vezes e o saldo foi de 1000 para 900 uma só vez. Isso é obrigatório porque, na rede, quem envia uma mensagem e não recebe resposta não sabe se a mensagem se perdeu ou se chegou e a resposta é que se perdeu. A única forma de garantir a entrega é reenviar, e sem idempotência cada reenvio poderia reservar, debitar ou creditar o valor de novo, fazendo o sistema ter valores errados.

**3. Por que o participante, depois de votar SIM, não pode decidir sozinho abortar (por exemplo, por timeout), mesmo que o coordenador esteja demorando?**

Porque só pelo timeout ter vencido o participante não tem como saber se o coordenador caiu ou não. Assim, ele não sabe se o coordenador já decidiu ou não. Nesse caso, se todos votaram SIM, o coordenador pode já ter decidido COMMIT, e a outra agência pode já ter aplicado o crédito, por exemplo. Se o participante do débito abortasse por conta própria, o crédito aconteceria sem o débito, e o sistema ficaria inconsistente. Da mesma forma, se fosse o participante do crédito a abortar sozinho, o débito aconteceria sem o crédito. Por isso, ele precisa continuar perguntando ao coordenador até obter a decisão, mesmo que o valor fique reservado enquanto isso.

**4. Por que o débito reserva o valor na fase 1 em vez de simplesmente debitar? O que poderia acontecer com duas transferências simultâneas da mesma conta sem a reserva?**

Porque, na fase 1, a transferência ainda não foi decidida e pode ser abortada. Se o participante debitasse o valor já na votação, um ABORT o obrigaria a devolver o dinheiro, e, até essa devolução, a conta mostraria um saldo menor do que o real. Com a reserva, o saldo não muda durante a votação, pois o valor só fica separado, sem poder ser usado por outra operação. Sem a reserva, duas transferências simultâneas poderiam usar o mesmo dinheiro. Por exemplo, em uma conta com saldo de 500, chegam ao mesmo tempo duas transferências de 300. Na votação, cada uma confere o saldo, vê 500 e vota SIM. Depois dos dois COMMITs, a conta ficaria com 500 - 300 - 300 = -100. Com a reserva, a primeira transferência reserva 300, e o saldo disponível cai para 200. Quando a segunda confere, vê só 200 disponíveis, menos do que os 300 pedidos, e vota NAO.

## Parte C

**1. O coordenador grava a decisão em disco antes de comunicá-la aos participantes. Por quê? O que poderia acontecer se a ordem fosse inversa e ele caísse entre as duas etapas?**

Porque a decisão só pode ser comunicada depois de estar garantida. Se o coordenador enviasse o COMMIT a um participante e caísse antes de gravar, ao voltar ele encontraria a transação ainda sem decisão no disco e aplicaria o aborto presumido. Assim, um participante já teria aplicado o COMMIT, enquanto o outro receberia ABORT. Isso levaria a inconsistências no sistema, como um débito sem crédito ou vice-versa. Gravando antes, se o coordenador cair depois de decidir, ele volta sabendo que a decisão foi COMMIT e reenvia exatamente essa decisão a quem ainda não confirmou.

**2. Explique por que o aborto presumido é seguro para transações que ficaram na fase 1, mas não seria seguro presumir COMMIT para elas.**

Na fase 1, o aborto é seguro porque nenhuma decisão foi tomada, então nenhum participante recebeu COMMIT e ninguém aplicou nada. No máximo, algum participante reservou o valor, e o ABORT apenas libera essa reserva. Porém, presumir COMMIT não seria seguro porque o coordenador não sabe como os participantes votaram. Algum deles pode ter votado NAO, como nos meus testes de saldo insuficiente e de conta inexistente, ou nem ter recebido a pergunta. Nesse caso, o participante que votou NAO não aplicaria a operação, enquanto o outro aplicaria, e o sistema ficaria inconsistente. 

**3. A mesma agência pode ser coordenadora e participante da mesma transação (ex.: a líder é a agência 2 e a conta de destino está nela). Isso causa algum problema para o protocolo? Como o código lida com isso?**

Não causa problema, porque os dois papéis ficam separados. O coordenador não trata esse caso de forma especial, porque ele envia o preparar e o decidir para a própria agência por HTTP, da mesma forma que faz com as outras. Além disso, o estado de cada papel fica guardado em lugares diferentes do arquivo de estado, o coordenador registra a transação em coordenacoes, e o participante, em participacoes. Assim, um papel não sobrescreve o outro. A única diferença é que, se essa agência cair, os dois papéis caem juntos. Mesmo assim, ao voltar, a recuperação do coordenador acontece primeiro, e o participante consegue consultar a decisão no próprio estado da agência.

**4. Compare com o Sprint 2 (debita e depois publica no RabbitMQ). Que garantia o 2PC dá e a abordagem anterior não dava? Que custo o 2PC introduz (latência, disponibilidade)?**

O 2PC garante a atomicidade da transferência, ou seja, o débito e o crédito acontecem juntos ou nenhum dos dois acontece. No Sprint 2, o débito era realizado na origem antes de o crédito ser confirmado, então, se a agência caísse, a mensagem se perdesse ou a conta de destino não existisse, o dinheiro sumia. Um dos custos é a latência, porque o cliente precisa esperar várias trocas de mensagens, como o encaminhamento à líder, os dois votos e as duas decisões, além das gravações em disco. Na Sprint 2, a resposta vinha logo depois de publicar a mensagem. Também há perda de disponibilidade, porque a líder e as duas agências envolvidas precisam estar no ar no momento da transferência. Antes, se a agência de destino estivesse fora do ar, o crédito ficava na fila do RabbitMQ e era entregue depois, enquanto agora a transferência é abortada.

## Parte D

### Cenário 1: participante fora do ar na fase 1

**O que eu fiz:** parei a agência 1 com `docker compose stop agencia-1` e pedi à agência 0 uma transferência de 100 da conta 0, da Ana, para a conta 1, da Maria. Depois, subi a agência 1 de novo com `docker compose start agencia-1`.

**O que eu esperava:** que o coordenador não recebesse o voto da agência 1 e, como o tempo de espera seria excedido, contasse isso como NAO e decidisse ABORT. Com isso, eu esperava também que a reserva feita na conta da Ana fosse liberada.

**O que eu observei:** a transferência foi recusada com 422, ABORT e o motivo "Agência não respondeu a tempo.". Enquanto a agência 1 estava fora do ar, a agência 2 reenviou a decisão a cada 3 segundos (2PC_DECISAO_ENVIADA). Quando a agência 1 voltou, ela recebeu o ABORT e a transação foi concluída (2PC_CONCLUIDA).

**Invariante:** foi respeitado. Antes e depois, a Ana tinha saldo 900 e a Maria, 900, com soma 1800 e nenhuma reserva presa.

### Cenário 2: participante cai depois de votar e antes de responder

**O que eu fiz:** ativei o ponto de falha participante-apos-votar na agência 0 e pedi uma transferência de 100 da conta 0, da Ana, para a conta 1, da Maria. Fiz o pedido pela agência 1, na porta 4001, porque a agência 0 é a que cai, e se o pedido fosse feito a ela, a conexão com o cliente cairia junto e ele não receberia resposta.

**O que eu esperava:** que a agência 0 votasse SIM e caísse antes de responder, e que o coordenador contasse isso como NAO e decidisse ABORT. Ao voltar, a agência 0 perguntaria ao coordenador, descobriria o ABORT e liberaria a reserva.

**O que eu observei:** a transferência foi recusada com ABORT e o motivo foi "Agência não respondeu a tempo.". No log da agência 0, apareceram 2PC_VOTO_SIM e [FALHA INJETADA]. Depois, a agência foi reiniciada pelo Docker e registrou 2PC_RESOLVIDA_POR_CONSULTA, com a decisão ABORT, e 2PC_ABORT_APLICADO, liberando a reserva.

**Invariante:** foi respeitado. Antes e depois, a Ana tinha saldo 900 e a Maria, 900, com soma 1800 e nenhuma reserva presa.

### Cenário 3: coordenador cai antes de decidir

**O que eu fiz:** ativei o ponto de falha coordenador-antes-de-decidir na agência 2, que é a líder, e pedi à agência 0 uma transferência de 100 da conta 0, da Ana, para a conta 1, da Maria.

**O que eu esperava:** que os participantes votassem SIM e reservassem o valor, e que a líder caísse antes de gravar a decisão. Ao voltar, ela aplicaria o aborto presumido, e os participantes, ao perguntarem a decisão, receberiam ABORT e liberariam as reservas.

**O que eu observei:** o cliente recebeu a mensagem "Coordenador indisponível. Nada foi aplicado; tente novamente.". No log da agência 2, apareceram [FALHA INJETADA] e, depois que o Docker a reiniciou, 2PC_ABORTO_PRESUMIDO e 2PC_CONCLUIDA com a decisão ABORT. Quando consultei as contas logo em seguida, a reserva já tinha sido liberada.

**Invariante:** foi respeitado. Antes e depois, a Ana tinha saldo 900 e a Maria, 900, com soma 1800 e nenhuma reserva presa.

### Cenário 4: coordenador cai depois de decidir COMMIT

**O que eu fiz:** ativei o ponto de falha coordenador-apos-decidir na agência 2, que é a líder, e pedi à agência 0 uma transferência de 100 da conta 0, da Ana, para a conta 1, da Maria.

**O que eu esperava:** que a líder gravasse a decisão COMMIT e caísse antes de entregá-la. O cliente receberia um erro, mas, ao voltar, a líder leria a decisão no disco e a transferência se completaria.

**O que eu observei:** o cliente recebeu 503 com a mensagem "Coordenador indisponível. Nada foi aplicado; tente novamente.". No log da agência 2, apareceram 2PC_DECISAO_COMMIT e [FALHA INJETADA]. Depois que o Docker a reiniciou, as agências 0 e 1 registraram 2PC_RESOLVIDA_POR_CONSULTA, com a decisão COMMIT, e 2PC_COMMIT_APLICADO, e a agência 2 registrou 2PC_CONCLUIDA. A Ana ficou com 800 e a Maria, com 1000. Ou seja, o cliente recebeu um erro dizendo que nada foi aplicado, mas a transferência aconteceu, e, se ele tentasse novamente, ela seria feita duas vezes.

**Invariante:** foi respeitado. Antes, a Ana tinha 900 e a Maria, 900, e depois, a Ana tinha 800 e a Maria, 1000, mantendo a soma em 1800 e sem nenhuma reserva presa.

### Cenário 5: o bloqueio do 2PC

**O que eu fiz:** zerei os volumes e criei as contas da Ana, com saldo 1000, e da Maria, com saldo 800. Ativei o ponto de falha coordenador-antes-de-decidir na agência 2, que é a líder, e pedi à agência 0 uma transferência de 100 da Ana para a Maria. Seguindo o roteiro, primeiro tentei parar a líder com `docker compose stop agencia-2` logo depois da queda, mas o Docker já a tinha reiniciado, e ela já tinha aplicado o aborto presumido e liberado as reservas antes de o comando ser executado. Por isso, desliguei o reinício automático dela com `docker update --restart=no iceibank-agencia-2-1`, para que ficasse fora do ar depois de cair. Com a líder parada, consultei a conta da Ana e tentei sacar 950. Por fim, religuei a líder com `docker compose start agencia-2`.

**O que eu esperava:** que os participantes votassem SIM e ficassem em dúvida, com o valor reservado e sem conseguir resolver a transação enquanto a líder estivesse fora do ar. Ao religar a líder, o bloqueio terminaria.

**O que eu observei:** o cliente recebeu 503 com a mensagem "Coordenador indisponível. Nada foi aplicado; tente novamente.", e a agência 2 ficou parada. A conta da Ana passou a mostrar saldo 1000, reservado 100 e disponível 900, e o saque de 950 foi recusado com "Saldo insuficiente.", mesmo sendo menor que o saldo, porque 100 estavam presos na transação em dúvida. No log da agência 0, apareceu 2PC_BLOQUEADA_AGUARDANDO_COORDENADOR. Quando religuei a líder, a agência 0 registrou 2PC_RESOLVIDA_POR_CONSULTA, com a decisão ABORT, e 2PC_ABORT_APLICADO, e a Ana voltou a ter 1000 disponíveis.

Também observei um comportamento inesperado do Bully, o que aconteceu foi que, com a líder fora do ar, a agência 0 registrou TORNOU_LIDER, declarando-se líder, mesmo com a agência 1, de ID maior, no ar. Investigando, vi que, nos containers, procurar o endereço de uma agência parada leva cerca de 5 segundos. Como as agências tentam o tempo todo falar com a líder fora do ar, essas buscas atrasam as mensagens do Bully entre as agências 0 e 1, que passam do prazo de 1 segundo e são descartadas.

**Invariante:** foi respeitado. Antes e depois, a Ana tinha 1000 e a Maria, 800, com soma 1800. Durante o bloqueio, a reserva ficou presa, mas foi liberada quando a líder voltou.

### Perguntas

**1. No cenário 2, o coordenador decidiu ABORT por timeout, mas o participante tinha votado SIM em disco. Por que isso não gera inconsistência? Quem "vence" e como o participante fica sabendo?**

Porque votar SIM não é decidir, e sim prometer aceitar a decisão do coordenador. O participante só reserva o valor e espera, sem aplicar nada por conta própria. Quem vence é o coordenador, que é o único que decide. Como ele decidiu ABORT, ninguém recebeu COMMIT, e os dois participantes abortaram. A agência 0 ficou sabendo ao ser reiniciada: perguntou ao coordenador, recebeu ABORT (2PC_RESOLVIDA_POR_CONSULTA) e liberou a reserva.

**2. No cenário 5, o dinheiro fica preso enquanto o coordenador está fora. Isso é uma falha de segurança (safety) ou de disponibilidade (liveness) do protocolo? Justifique.**

É uma falha de disponibilidade. A segurança foi mantida, porque nenhum dinheiro foi criado ou destruído e a soma dos saldos continuou 1800. O que falhou foi o progresso, pois a transação não terminou, e os 100 reservados ficaram bloqueados, a ponto de um saque de 950 ser recusado, até a líder voltar. O 2PC sacrifica a disponibilidade para preservar a segurança.

**3. No cenário 4, o cliente recebeu um erro, mas a transferência se completou depois. Isso é aceitável para um banco? O que a API poderia oferecer para que o cliente descubra o resultado real? (Dica: na Parte F você cria justamente um comprovante consultável por txId.)**

Não é aceitável, porque a mensagem diz "Nada foi aplicado; tente novamente", mas a transferência aconteceu, e, se o cliente tentar de novo, ela é feita duas vezes. A API deveria informar que o resultado é desconhecido e permitir consultar o resultado real. A API poderia fornecer uma forma de o próprio cliente enviar um identificador em cada pedido, para poder consultá-lo e para que uma repetição com o mesmo identificador não duplicasse a transferência.

**4. Se a líder cair e o Bully eleger outra agência, quem resolve as transações em andamento da líder antiga? O código deste roteiro cobre esse caso? Explique o que acontece e o que faltaria.**

Ninguém além da líder antiga, então o código não cobre esse caso. Os participantes só perguntam a ela, e o registro das transações fica só no disco dela. A nova líder coordena as novas transferências, mas nao sabe das antigas, que ficam bloqueadas até a líder antiga voltar. No cenário 5, a agência 0 chegou a se declarar líder, mas os participantes continuaram esperando a agência 2. Faltaria guardar as decisões em um lugar acessível à nova líder, como um armazenamento replicado.


## Parte E

**Depois de uma transferência bem-sucedida:** cada agência mostrou a transação do seu ponto de vista. A agência 2, que é a líder, apareceu como coordenador, com estado CONCLUIDA e decisão COMMIT. As agências 0 e 1 apareceram como participantes, a 0 com o DEBITO da conta 0 e a 1 com o CREDITO na conta 1, ambas com estado COMMITADO. O mesmo txId aparece nas três, mostrando que é a mesma transação.

**Durante o bloqueio:** as agências 0 e 1 mostraram a transação com estado PREPARADO, ou seja, votaram SIM e estavam aguardando a decisão. O coordenador apareceu como fora do ar, porque o script não conseguia consultá-lo, e no disco dele a transação estava em PREPARANDO, já que ele caiu antes de decidir. Depois que a líder voltou, os participantes passaram a ABORTADO e o coordenador a CONCLUIDA com decisão ABORT.

Como o meu OFFSET é 22 e os containers usam as portas 4000 a 4002, precisei rodar o script com PORTA_BASE=4000. Sem isso, ele estava procurando as agências nas portas 4022 a 4024 e mostrava todas como fora do ar.

### Perguntas

**1. O estado das transações só cresce: nada é removido. Num sistema real, isso é um problema? Que política de limpeza (e que cuidado com o aborto presumido) você proporia?**

Sim, porque o arquivo de estado é regravado inteiro a cada mudança, então, com muitas transações, as gravações ficariam lentas, e a agência demoraria mais para carregar o estado ao reiniciar. Eu proporia apagar só as transações terminadas, depois de um tempo, e nunca as que estão em andamento. Mas teria que ter o cuidado de que o coordenador responde ABORT para transações que não conhece, então, se ele apagasse uma transação com COMMIT antes de todos os participantes confirmarem, um participante que perguntasse depois receberia ABORT por engano. Por isso, o coordenador só pode apagar uma transação depois que todos confirmaram.

**2. Os logs de eventos usam o relógio vetorial do Sprint 2. Em que situação o vetor ajuda a entender uma falha do 2PC que o horário de parede não ajudaria?**

O horário de parede só mostra quando cada agência registrou um evento, e os relógios de máquinas diferentes podem estar dessincronizados, assim, não é possível afirmar com certeza que um evento causou outro. Já o vetor mostra o que cada agência já sabia das outras em um determinado momento, permitindo afirmar uma relação de causalidade entre os eventos. Por exemplo, nos cenários de falha do coordenador, o vetor confirma que o 2PC_ABORT_APLICADO de um participante aconteceu depois de ele receber a decisão do coordenador. 

## Parte F

**1. A Lambda gerar-comprovante é idempotente. Mostre no código onde isso é garantido e descreva um cenário concreto em que a mesma mensagem chega duas vezes.**

A idempotência está em dois pontos. No S3, o nome do arquivo é `comprovantes/${txId}.json`, então reprocessar a mesma mensagem só sobrescreve o arquivo. No DynamoDB, a condição `attribute_not_exists(txId)` recusa um segundo registro com o mesmo txId, e essa recusa é ignorada no código. A mesma mensagem chega duas vezes, por exemplo, quando a Lambda grava o comprovante mas estoura o tempo limite antes de avisar a fila. A fila entende que a mensagem não foi processada e a entrega de novo, mas o resultado continua sendo um único comprovante.

**2. Por que usar batchItemFailures em vez de simplesmente lançar uma exceção quando uma mensagem do lote falha? O que aconteceria com as outras mensagens do lote?**

A Lambda recebe as mensagens em lotes. Ao lançar uma exceção, a fila devolveria o lote inteiro, inclusive as mensagens que já tinham dado certo, e uma única mensagem com defeito travaria as outras a cada tentativa. Com `batchItemFailures`, apenas as mensagens que falharam voltam para a fila.

**3. Se a coordenadora cair depois de gravar a decisão e antes de publicar o evento, esse comprovante nunca será gerado (a recuperação da Parte C não republica). Isso é aceitável? Pesquise o padrão outbox e descreva como o aplicaria aqui.**

No ICEIBank, que é um projeto de estudo, é aceitável, porque os saldos continuam certos e a transferência não depende do comprovante. Num banco real, não seria, porque o cliente ficaria sem como provar uma transferência que aconteceu, e o banco precisa ter o registro de todas as operações para atender reclamações e prestar contas aos órgãos que fiscalizam o sistema financeiro. Com o padrão outbox, eu salvaria o evento como "a publicar" no mesmo arquivo e no mesmo momento em que salvo a decisão, assim, ou os dois ficam salvos, ou nenhum fica. De tempos em tempos, a agência tentaria publicar esses eventos e só os apagaria da lista depois que o SNS confirmasse o recebimento. Se a agência caísse, ao voltar ela encontraria os eventos que ficaram na lista e os publicaria. Se um evento fosse publicado duas vezes, não haveria problema, porque a Lambda não cria um segundo comprovante para o mesmo txId.

**4. Compare, para o ICEIBank, rodar a coordenação em containers e rodar o comprovante em serverless. O que cada modelo facilita ou dificulta (escala, custo, estado, latência de partida)? Por que o 2PC seria uma má ideia dentro de uma função serverless?**

Os containers ficam sempre no ar, guardam estado no volume e respondem rápido, mas custam o tempo todo e escalam manualmente. O serverless escala sozinho e só cobra quando executa, mas não guarda estado entre execuções e tem uma partida lenta. O 2PC seria uma má ideia numa função serverless porque o coordenador precisa guardar a decisão e continuar disponível para os participantes em dúvida. Uma função serverless perde a memória ao terminar, tem tempo máximo de execução e não tem um endereço fixo para os participantes perguntarem a decisão, o que deixaria as reservas presas.

**5. O LocalStack é um emulador. Cite um aspecto em que a AWS real pode se comportar de forma diferente e que você só descobriria ao implantar de verdade (pense em permissões, limites, latência e custos).**

O que se comportaria diferente é o sistema de permissões. O papel `lambda-role`, criado no `init.sh`, não dá à Lambda permissão para ler a fila nem para gravar no S3 e no DynamoDB. No LocalStack funcionou porque, por padrão, ele não verifica as permissões do IAM, mas na AWS real a Lambda receberia `AccessDenied`, e isso só seria descoberto ao implantar.

## Funcionalidade adicional

**Endpoint de saúde**

A funcionalidade adicional escolhida foi um endpoint de saúde, feito no backend em Java. Cada agência ganhou a rota pública `GET /saude`, que responde se a agência está funcionando, qual é o número dela, qual líder ela conhece e quantas contas guarda, por exemplo `{"status":"ok","idAgencia":0,"lider":2,"contas":1}`. A rota não exige token porque é chamada pelo próprio Docker, e as demais rotas continuam protegidas pelo JWT.

No `docker-compose.java.yml`, cada agência recebeu um `healthcheck` que chama a `/saude` a cada 5 segundos. Antes, o Docker só sabia se o programa Java estava rodando, mas não se a agência já tinha terminado de iniciar e conseguia atender pedidos. Agora o `docker compose ps` mostra `health: starting` enquanto a agência sobe, `healthy` quando a `/saude` responde e `unhealthy` se ela deixar de responder três vezes seguidas. Nos testes, com as três agências ligadas, todas apareceram como `healthy` e responderam à `/saude`. Com elas desligadas, apareceram como `Exited` e a rota deixou de responder.

Uma limitação dessa escolha é que o Docker Compose apenas mostra que uma agência está `unhealthy`, sem reiniciá-la. Quem reinicia uma agência que caiu é o `restart: on-failure`, que já existia.

## Migração para Java

Os containers em Java ficam no arquivo `docker-compose.java.yml`, separado do `docker-compose.yml` do Node, e usam as portas 4022 a 4024, que correspondem ao offset 22. As duas Lambdas, `gerar-comprovante` e `consultar-comprovante`, também foram reescritas em Java, no projeto `serverless/comprovantes-java`, e são criadas pelo script `localstack/init-java.sh`. Como as Lambdas em Java demoram mais para iniciar, foi necessário aumentar o tempo que o LocalStack espera por elas, e o script passou a aguardar as duas funções ficarem prontas antes de terminar.

Na migração, as transferências deixaram de usar a mensageria do RabbitMQ e passaram a usar o 2PC. A mensageria de transferências foi a parte principal do Sprint 2 e foi mantida no código (`ConsumidorCreditos`, `MensagemCredito` e a fila `fila-agencia-<id>`), mas não é mais chamada. A troca foi necessária porque, com o RabbitMQ, a agência de origem debitava o valor na hora e só depois publicava o crédito, então uma falha entre as duas etapas podia deixar o dinheiro debitado sem ser creditado. Com o 2PC, o débito e o crédito são aplicados juntos ou nenhum dos dois é aplicado. O RabbitMQ continua em uso para os alertas de saldo baixo, que foram a funcionalidade adicional do Sprint 2.
