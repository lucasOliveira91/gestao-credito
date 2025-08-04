package com.example.gestao_credito.dominio.portas

import com.example.gestao_credito.dominio.modelo.StatusTransacao
import com.example.gestao_credito.dominio.modelo.TipoTransacao
import com.example.gestao_credito.dominio.modelo.Transacao
import org.slf4j.LoggerFactory
import org.springframework.cache.annotation.CacheEvict
import org.springframework.cache.annotation.Cacheable
import org.springframework.cache.annotation.Caching
import org.springframework.dao.OptimisticLockingFailureException
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

@Service
class TransacaoServico(
    private val transacaoRepositorio: TransacaoRepositorio,
    private val notificacaoServico: NotificacaoServico
) {
    private val logger = LoggerFactory.getLogger(javaClass)
    
    private val verificacaoLock = ReentrantLock()
    private val reconciliacaoLock = ReentrantLock()

    @Transactional
    fun criarTransacao(
        idParceiro: String,
        tipo: TipoTransacao,
        valor: BigDecimal,
        descricao: String,
        idempotencyKey: String? = null
    ): Transacao {
        if (idempotencyKey != null) {
            val transacaoExistente = transacaoRepositorio.buscarPorIdempotencyKey(idempotencyKey)
            if (transacaoExistente != null) {
                logger.info("Transação com idempotencyKey $idempotencyKey já existe, retornando existente")
                return transacaoExistente
            }
        }

        val transacao = Transacao(
            id = UUID.randomUUID().toString(),
            idParceiro = idParceiro,
            tipo = tipo,
            valor = valor,
            descricao = descricao,
            dataHora = LocalDateTime.now(),
            status = StatusTransacao.PENDENTE,
            idempotencyKey = idempotencyKey
        )

        logger.info("Criando nova transação: tipo=${tipo}, valor=${valor}, parceiro=${idParceiro}")
        val transacaoSalva = transacaoRepositorio.salvar(transacao)

        if (notificacaoServico.isTransacaoSignificativa(transacaoSalva)) {
            try {
                notificacaoServico.notificarTransacao(transacaoSalva)
                logger.info("Notificação enviada para transação: ${transacaoSalva.id}")
            } catch (e: Exception) {
                logger.error("Erro ao enviar notificação: ${e.message}")
            }
        }

        return transacaoSalva
    }

    @Cacheable(cacheNames = ["transacaoPorId"], key = "#id", unless = "#result == null")
    fun buscarTransacao(id: String): Transacao? {
        logger.debug("Buscando transação do banco de dados: $id")
        return transacaoRepositorio.buscarPorId(id)
    }

    @Cacheable(cacheNames = ["transacoesPorParceiro"], key = "#idParceiro")
    fun buscarHistoricoPorParceiro(idParceiro: String): List<Transacao> {
        logger.debug("Buscando histórico de transações do banco de dados para parceiro: $idParceiro")
        return transacaoRepositorio.buscarPorParceiro(idParceiro)
    }

    @Transactional
    @Caching(evict = [
        CacheEvict(cacheNames = ["transacaoPorId"], key = "#id"),
        CacheEvict(cacheNames = ["transacoesPorParceiro"], allEntries = true)
    ])
    fun atualizarStatusTransacao(id: String, novoStatus: StatusTransacao): Transacao? {
        val transacao = transacaoRepositorio.buscarPorId(id)
        if (transacao == null) {
            logger.error("Transação não encontrada para atualização de status: $id")
            return null
        }

        logger.info("Atualizando status da transação $id: ${transacao.status} -> $novoStatus")
        try {
            return transacaoRepositorio.atualizarStatus(id, novoStatus)
        } catch (e: OptimisticLockingFailureException) {
            logger.warn("Conflito de versão ao atualizar status da transação. Tentando novamente.")
            val transacaoAtualizada = transacaoRepositorio.buscarPorId(id)
            if (transacaoAtualizada != null) {
                return transacaoRepositorio.atualizarStatus(id, novoStatus)
            } else {
                logger.error("Transação não encontrada durante retry: $id")
                return null
            }
        }
    }

    @Scheduled(fixedRateString = "\${reconciliacao.intervalo-verificacao:300000}")
    @Transactional
    fun verificarTransacoesPendentes(): Int {
        if (!verificacaoLock.tryLock()) {
            logger.info("Verificação de transações pendentes já está em execução em outra thread/instância")
            return 0
        }
        
        try {
            logger.info("Iniciando verificação de transações pendentes")
            
            val tempoPendenteMinutos = System.getProperty("reconciliacao.tempo-pendente-minutos", "30").toInt()
            val limiteHorario = LocalDateTime.now().minusMinutes(tempoPendenteMinutos.toLong())
            val transacoesPendentes = transacaoRepositorio.buscarTransacoesPendentesAntigas(limiteHorario)
            
            if (transacoesPendentes.isEmpty()) {
                logger.info("Nenhuma transação pendente antiga encontrada")
                return 0
            }
            
            logger.info("Encontradas ${transacoesPendentes.size} transações pendentes antigas")
            
            var processadas = 0
            for (transacao in transacoesPendentes) {
                try {
                    transacaoRepositorio.moverParaDLQ(
                        transacao.id, 
                        "Transação pendente por mais de $tempoPendenteMinutos minutos"
                    )
                    logger.info("Transação ${transacao.id} movida para DLQ para reconciliação")
                    processadas++
                } catch (e: Exception) {
                    logger.error("Erro ao mover transação pendente ${transacao.id} para DLQ: ${e.message}")
                }
            }
            
            logger.info("Verificação de transações pendentes concluída. Processadas: $processadas de ${transacoesPendentes.size}")
            return processadas
        } finally {
            verificacaoLock.unlock()
            logger.debug("Lock de verificação liberado")
        }
    }
    
    @Scheduled(fixedRateString = "\${reconciliacao.intervalo-reconciliacao:600000}")
    @Transactional
    fun reconciliarTransacoes(): Int {
        if (!reconciliacaoLock.tryLock()) {
            logger.info("Reconciliação de transações já está em execução em outra thread/instância")
            return 0
        }
        
        try {
            logger.info("Iniciando reconciliação de transações")
            
            val maxTentativas = System.getProperty("reconciliacao.max-tentativas", "3").toInt()
            
            val transacoesParaReconciliar = transacaoRepositorio.buscarTransacoesAguardandoReconciliacao(maxTentativas)
            
            if (transacoesParaReconciliar.isEmpty()) {
                logger.info("Nenhuma transação aguardando reconciliação encontrada")
                return 0
            }
            
            logger.info("Encontradas ${transacoesParaReconciliar.size} transações para reconciliar")
            
            val transacoesPorParceiro = transacoesParaReconciliar.groupBy { it.idParceiro }
            
            var reconciliadas = 0
            
            for ((idParceiro, transacoes) in transacoesPorParceiro) {
                logger.info("Processando lote de ${transacoes.size} transações para parceiro: $idParceiro")
                
                var delayMs = 100L
                
                for (transacao in transacoes) {
                    var tentativasRestantes = 3
                    var ultimoErro: Exception? = null
                    
                    while (tentativasRestantes > 0) {
                        try {
                            transacaoRepositorio.atualizarTentativaReconciliacao(transacao.id, null)
                            
                            transacaoRepositorio.atualizarStatus(transacao.id, StatusTransacao.EM_PROCESSAMENTO_DLQ)
                            
                            val sucesso = Math.random() > 0.3
                            
                            if (sucesso) {
                                transacaoRepositorio.atualizarStatus(transacao.id, StatusTransacao.CONCLUIDA)
                                logger.info("Transação ${transacao.id} reconciliada com sucesso após ${transacao.tentativasReconciliacao} tentativas")
                                reconciliadas++
                                break
                            } else {
                                tentativasRestantes--
                                if (tentativasRestantes > 0) {
                                    logger.warn("Falha ao reconciliar transação ${transacao.id}, tentando novamente em ${delayMs}ms (${tentativasRestantes} tentativas restantes)")
                                    Thread.sleep(delayMs)
                                    delayMs *= 2
                                } else {
                                    transacaoRepositorio.atualizarStatus(transacao.id, StatusTransacao.AGUARDANDO_RECONCILIACAO)
                                    transacaoRepositorio.atualizarTentativaReconciliacao(
                                        transacao.id, 
                                        "Falha na tentativa de reconciliação #${transacao.tentativasReconciliacao + 1}"
                                    )
                                    logger.warn("Falha ao reconciliar transação ${transacao.id} após múltiplas tentativas")
                                    
                                    if (transacao.tentativasReconciliacao + 1 >= maxTentativas) {
                                        transacaoRepositorio.atualizarStatus(transacao.id, StatusTransacao.FALHA)
                                        logger.error("Transação ${transacao.id} marcada como FALHA após ${maxTentativas} tentativas de reconciliação")
                                    }
                                }
                            }
                        } catch (e: OptimisticLockingFailureException) {
                            tentativasRestantes--
                            ultimoErro = e
                            logger.warn("Conflito de versão ao reconciliar transação ${transacao.id}, tentando novamente em ${delayMs}ms")
                            Thread.sleep(delayMs)
                            delayMs *= 2
                        } catch (e: Exception) {
                            logger.error("Erro ao reconciliar transação ${transacao.id}: ${e.message}")
                            ultimoErro = e
                            break
                        }
                    }
                    
                    if (tentativasRestantes == 0 || ultimoErro != null) {
                        try {
                            transacaoRepositorio.atualizarStatus(transacao.id, StatusTransacao.AGUARDANDO_RECONCILIACAO)
                            transacaoRepositorio.atualizarTentativaReconciliacao(
                                transacao.id, 
                                "Erro: ${ultimoErro?.message ?: "Máximo de tentativas atingido"}"
                            )
                        } catch (e: Exception) {
                            logger.error("Erro ao atualizar status da transação ${transacao.id} após falha: ${e.message}")
                        }
                    }
                }
            }
            
            logger.info("Reconciliação concluída. Reconciliadas com sucesso: $reconciliadas de ${transacoesParaReconciliar.size}")
            return reconciliadas
        } finally {
            reconciliacaoLock.unlock()
            logger.debug("Lock de reconciliação liberado")
        }
    }

    @Cacheable(cacheNames = ["transacaoPorIdempotencyKey"], key = "#idempotencyKey", unless = "#result == null")
    fun buscarPorIdempotencyKey(idempotencyKey: String): Transacao? {
        logger.debug("Buscando transação por idempotencyKey do banco de dados: $idempotencyKey")
        return transacaoRepositorio.buscarPorIdempotencyKey(idempotencyKey)
    }
}