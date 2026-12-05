import express from 'express';
import * as config from './config.js';
import EstadoDuravel from './services/armazenamento.js';
import RelogioVetorial from './services/vectorClock.js';
import RegistroEventos from './services/eventLog.js';
import criarServicoBully from './services/bullyService.js';
import criarParticipante from './services/participante.js';
import criarContasController from './controllers/contasController.js';
import criarProtocoloController from './controllers/protocoloController.js';
import criarRotas from './routes.js';

const idAgencia = parseInt(process.env.AGENCIA_ID, 10);
if (![0, 1, 2].includes(idAgencia)) {
  console.error('Defina AGENCIA_ID com 0, 1 ou 2.');
  process.exit(1);
}
if (!config.TOKEN_INTERNO) {
  console.error('Defina TOKEN_INTERNO (segredo compartilhado entre as agências).');
  process.exit(1);
}

const estado = new EstadoDuravel(idAgencia);
const relogio = new RelogioVetorial(idAgencia, config.NUMERO_AGENCIAS);
const registro = new RegistroEventos(`agencia-${idAgencia}`);
const bully = criarServicoBully(idAgencia, relogio, registro);
const participante = criarParticipante({ idAgencia, relogio, registro, estado });

const naoImplementado = (req, res) => res.status(501).json({ erro: 'Disponível a partir da Parte C.' });
const transferencias = { transferir: naoImplementado, coordenarARequisicao: naoImplementado };
const coordenador = { statusDe: (txId) => ({ txId, decisao: null }) };

const app = express();
app.use(express.json());
app.use(
  criarRotas({
    contas: criarContasController({ idAgencia, estado, relogio, registro }),
    transferencias,
    protocolo: criarProtocoloController({ bully, participante, coordenador, estado, relogio }),
  })
);

const porta = new URL(config.AGENCIAS[idAgencia].url).port;
app.listen(porta, () => {
  console.log(`Agência ${idAgencia} no ar na porta ${porta}`);
  participante.iniciarResolucao();
  bully.iniciarEleicao();
  bully.iniciarHeartbeat();
});
