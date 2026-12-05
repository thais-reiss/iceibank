import express from 'express';

function criarRotas({ contas, bully, idAgencia }) {
  const router = express.Router();

  router.post('/contas', contas.criar);
  router.get('/contas/:id', contas.obter);
  router.post('/contas/:id/depositar', contas.depositar);
  router.post('/contas/:id/sacar', contas.sacar);

  router.post('/bully/eleicao', (req, res) => {
    const { origemId, vetorEnvio } = req.body;
    bully.receberEleicao(origemId, vetorEnvio);
    res.sendStatus(200);
  });

  router.post('/bully/coordenador', (req, res) => {
    const { liderId, vetorEnvio } = req.body;
    bully.receberCoordenador(liderId, vetorEnvio);
    res.sendStatus(200);
  });

  router.get('/bully/lider', (req, res) => {
    res.json({ idAgencia, liderAtual: bully.obterLiderAtual() });
  });

  return router;
}

export default criarRotas;
