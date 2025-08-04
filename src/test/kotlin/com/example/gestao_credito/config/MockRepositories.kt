package com.example.gestao_credito.config

import com.example.gestao_credito.dominio.modelo.Parceiro
import com.example.gestao_credito.dominio.modelo.StatusTransacao
import com.example.gestao_credito.dominio.modelo.Transacao
import com.example.gestao_credito.dominio.portas.ParceiroRepositorio
import com.example.gestao_credito.dominio.portas.TransacaoRepositorio
import org.slf4j.LoggerFactory
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap

class MockParceiroRepositorio : ParceiroRepositorio {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val parceiros = ConcurrentHashMap<String, Parceiro>()

    override fun buscarPorId(id: String): Parceiro? {
        logger.info("Mock: Buscando parceiro com ID: $id")
        return parceiros[id]
    }

    override fun salvar(parceiro: Parceiro): Parceiro {
        logger.info("Mock: Salvando parceiro: ${parceiro.nome}")
        parceiros[parceiro.id] = parceiro
        return parceiro
    }

    override fun atualizarSaldo(id: String, novoSaldo: BigDecimal): Parceiro? {
        logger.info("Mock: Atualizando saldo do parceiro $id para $novoSaldo")
        val parceiro = parceiros[id] ?: return null
        val parceiroAtualizado = parceiro.copy(saldoCredito = novoSaldo)
        parceiros[id] = parceiroAtualizado
        return parceiroAtualizado
    }

    override fun listarTodos(): List<Parceiro> {
        logger.info("Mock: Listando todos os parceiros")
        return parceiros.values.toList()
    }

    fun limparDados() {
        parceiros.clear()
    }
}

class MockTransacaoRepositorio : TransacaoRepositorio {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val transacoes = ConcurrentHashMap<String, Transacao>()
    private val transacoesPorIdempotencyKey = ConcurrentHashMap<String, String>()

    override fun salvar(transacao: Transacao): Transacao {
        logger.info("Mock: Salvando transação: ${transacao.id}")
        transacoes[transacao.id] = transacao
        
        transacao.idempotencyKey?.let { key ->
            transacoesPorIdempotencyKey[key] = transacao.id
        }
        
        return transacao
    }

    override fun buscarPorId(id: String): Transacao? {
        logger.info("Mock: Buscando transação com ID: $id")
        return transacoes[id]
    }

    override fun buscarPorIdempotencyKey(idempotencyKey: String): Transacao? {
        logger.info("Mock: Buscando transação com idempotencyKey: $idempotencyKey")
        val id = transacoesPorIdempotencyKey[idempotencyKey] ?: return null
        return transacoes[id]
    }

    override fun buscarPorParceiro(idParceiro: String): List<Transacao> {
        logger.info("Mock: Buscando transações do parceiro: $idParceiro")
        return transacoes.values.filter { it.idParceiro == idParceiro }
    }

    override fun buscarPorStatus(status: StatusTransacao): List<Transacao> {
        logger.info("Mock: Buscando transações com status: $status")
        return transacoes.values.filter { it.status == status }
    }

    override fun buscarTransacoesPendentesAntigas(antes: LocalDateTime): List<Transacao> {
        logger.info("Mock: Buscando transações pendentes antigas antes de: $antes")
        return transacoes.values.filter { 
            it.status == StatusTransacao.PENDENTE && it.dataHora.isBefore(antes) 
        }
    }

    override fun atualizarStatus(id: String, novoStatus: StatusTransacao): Transacao? {
        logger.info("Mock: Atualizando status da transação $id para $novoStatus")
        val transacao = transacoes[id] ?: return null
        val transacaoAtualizada = transacao.copy(status = novoStatus)
        transacoes[id] = transacaoAtualizada
        return transacaoAtualizada
    }
    
    override fun atualizarTentativaReconciliacao(id: String, erro: String?): Transacao? {
        logger.info("Mock: Atualizando tentativa de reconciliação da transação $id")
        val transacao = transacoes[id] ?: return null
        
        val transacaoAtualizada = transacao.copy()
        
        transacaoAtualizada.tentativasReconciliacao += 1
        
        transacaoAtualizada.ultimaTentativaReconciliacao = LocalDateTime.now()
        
        if (erro != null) {
            transacaoAtualizada.ultimoErro = erro
        }
        
        transacoes[id] = transacaoAtualizada
        
        return transacaoAtualizada
    }
    
    override fun moverParaDLQ(id: String, erro: String?): Transacao? {
        logger.info("Mock: Movendo transação $id para DLQ")
        val transacao = transacoes[id] ?: return null
        
        val transacaoAtualizada = transacao.copy()
        
        transacaoAtualizada.status = StatusTransacao.AGUARDANDO_RECONCILIACAO
        
        transacaoAtualizada.dataEntradaDLQ = LocalDateTime.now()
        
        transacaoAtualizada.tentativasReconciliacao = 0
        
        if (erro != null) {
            transacaoAtualizada.ultimoErro = erro
        }
        
        transacoes[id] = transacaoAtualizada
        
        return transacaoAtualizada
    }
    
    override fun buscarTransacoesAguardandoReconciliacao(maxTentativas: Int): List<Transacao> {
        logger.info("Mock: Buscando transações aguardando reconciliação com menos de $maxTentativas tentativas")
        return transacoes.values.filter { 
            it.status == StatusTransacao.AGUARDANDO_RECONCILIACAO && 
            it.tentativasReconciliacao < maxTentativas 
        }
    }

    fun limparDados() {
        transacoes.clear()
        transacoesPorIdempotencyKey.clear()
    }
}