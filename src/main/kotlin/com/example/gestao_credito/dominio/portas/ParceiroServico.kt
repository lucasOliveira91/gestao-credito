package com.example.gestao_credito.dominio.portas

import com.example.gestao_credito.dominio.modelo.Parceiro
import com.example.gestao_credito.dominio.modelo.StatusTransacao
import com.example.gestao_credito.dominio.modelo.TipoTransacao
import org.redisson.api.RedissonClient
import org.slf4j.LoggerFactory
import org.springframework.cache.annotation.CacheEvict
import org.springframework.cache.annotation.Cacheable
import org.springframework.dao.OptimisticLockingFailureException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.util.UUID
import java.util.concurrent.TimeUnit

@Service
class ParceiroServico(
    private val parceiroRepositorio: ParceiroRepositorio,
    private val transacaoServico: TransacaoServico,
    private val redissonClient: RedissonClient
) {
    private val logger = LoggerFactory.getLogger(javaClass)
    
    private val LOCK_WAIT_TIME = 10L
    
    private val LOCK_LEASE_TIME = 5L

    @Cacheable(cacheNames = ["parceiroPorId"], key = "#id", unless = "#result == null")
    fun buscarParceiro(id: String): Parceiro? {
        logger.info("Buscando parceiro do banco de dados: $id")
        return parceiroRepositorio.buscarPorId(id)
    }

    @CacheEvict(cacheNames = ["parceiroPorId", "parceiros"], allEntries = true)
    fun criarParceiro(parceiro: Parceiro): Parceiro {
        logger.info("Criando novo parceiro: ${parceiro.nome}")
        return parceiroRepositorio.salvar(parceiro)
    }

    @Cacheable(cacheNames = ["parceiroPorId"], key = "'saldo:' + #idParceiro", unless = "#result == null")
    fun consultarSaldo(idParceiro: String): BigDecimal? {
        logger.info("Consultando saldo do banco de dados: $idParceiro")
        val parceiro = parceiroRepositorio.buscarPorId(idParceiro)
        return parceiro?.saldoCredito
    }

    @Transactional
    @CacheEvict(cacheNames = ["parceiroPorId"], key = "#idParceiro", allEntries = false)
    fun adicionarCreditos(
        idParceiro: String, 
        valor: BigDecimal, 
        descricao: String,
        idempotencyKey: String?
    ): Boolean {
        if (valor <= BigDecimal.ZERO) {
            logger.error("Valor de crédito inválido: $valor")
            return false
        }

        if (idempotencyKey != null) {
            val transacaoExistente = transacaoServico.buscarPorIdempotencyKey(idempotencyKey)
            if (transacaoExistente != null) {
                logger.info("Transação já processada com idempotencyKey: $idempotencyKey")
                if (transacaoExistente.status == StatusTransacao.AGUARDANDO_RECONCILIACAO || 
                    transacaoExistente.status == StatusTransacao.EM_PROCESSAMENTO_DLQ) {
                    logger.info("Transação está em processo de reconciliação: $idempotencyKey")
                    return false
                }
                return transacaoExistente.status == StatusTransacao.CONCLUIDA
            }
        }

        val lock = redissonClient.getLock("parceiro:$idParceiro")
        
        try {
            val lockObtido = lock.tryLock(LOCK_WAIT_TIME, LOCK_LEASE_TIME, TimeUnit.SECONDS)
            
            if (!lockObtido) {
                logger.error("Não foi possível obter lock para o parceiro: $idParceiro. Operação cancelada.")
                return false
            }
            
            try {
                val parceiro = parceiroRepositorio.buscarPorId(idParceiro)
                if (parceiro == null) {
                    logger.error("Parceiro não encontrado: $idParceiro")
                    return false
                }

                val idempotencyKeyFinal = idempotencyKey ?: UUID.randomUUID().toString()
                
                try {
                    val transacao = transacaoServico.criarTransacao(
                        idParceiro = idParceiro,
                        tipo = TipoTransacao.CREDITO,
                        valor = valor,
                        descricao = descricao,
                        idempotencyKey = idempotencyKeyFinal
                    )

                    try {
                        val novoSaldo = parceiro.saldoCredito.add(valor)
                        
                        try {
                            parceiroRepositorio.atualizarSaldo(idParceiro, novoSaldo)
                        } catch (e: OptimisticLockingFailureException) {
                            logger.warn("Conflito de versão ao atualizar saldo. Tentando novamente.")
                            val parceiroAtualizado = parceiroRepositorio.buscarPorId(idParceiro)
                            if (parceiroAtualizado != null) {
                                val novoSaldoAtualizado = parceiroAtualizado.saldoCredito.add(valor)
                                parceiroRepositorio.atualizarSaldo(idParceiro, novoSaldoAtualizado)
                            } else {
                                throw IllegalStateException("Parceiro não encontrado durante retry")
                            }
                        }

                        transacaoServico.atualizarStatusTransacao(transacao.id, StatusTransacao.CONCLUIDA)

                        logger.info("Créditos adicionados com sucesso: $valor para parceiro: $idParceiro")
                        return true
                    } catch (e: Exception) {
                        logger.error("Erro ao processar adição de créditos: ${e.message}")
                        
                        try {
                            transacaoServico.atualizarStatusTransacao(transacao.id, StatusTransacao.AGUARDANDO_RECONCILIACAO)
                            logger.info("Transação ${transacao.id} movida para reconciliação")
                        } catch (ex: Exception) {
                            logger.error("Erro ao mover transação para reconciliação: ${ex.message}")
                        }
                        
                        return false
                    }
                } catch (e: Exception) {
                    logger.error("Erro ao criar transação para adição de créditos: ${e.message}")
                    return false
                }
            } finally {
                if (lock.isHeldByCurrentThread) {
                    lock.unlock()
                    logger.debug("Lock liberado para parceiro: $idParceiro")
                }
            }
        } catch (e: Exception) {
            logger.error("Erro ao processar lock para adição de créditos: ${e.message}")
            return false
        }
    }

    @Transactional
    @CacheEvict(cacheNames = ["parceiroPorId"], key = "#idParceiro", allEntries = false)
    fun consumirCreditos(
        idParceiro: String, 
        valor: BigDecimal, 
        descricao: String,
        idempotencyKey: String?
    ): Boolean {
        if (valor <= BigDecimal.ZERO) {
            logger.error("Valor de débito inválido: $valor")
            return false
        }

        if (idempotencyKey != null) {
            val transacaoExistente = transacaoServico.buscarPorIdempotencyKey(idempotencyKey)
            if (transacaoExistente != null) {
                logger.info("Transação já processada com idempotencyKey: $idempotencyKey")
                if (transacaoExistente.status == StatusTransacao.AGUARDANDO_RECONCILIACAO || 
                    transacaoExistente.status == StatusTransacao.EM_PROCESSAMENTO_DLQ) {
                    logger.info("Transação está em processo de reconciliação: $idempotencyKey")
                    return false
                }
                return transacaoExistente.status == StatusTransacao.CONCLUIDA
            }
        }

        val lock = redissonClient.getLock("parceiro:$idParceiro")
        
        try {
            val lockObtido = lock.tryLock(LOCK_WAIT_TIME, LOCK_LEASE_TIME, TimeUnit.SECONDS)
            
            if (!lockObtido) {
                logger.error("Não foi possível obter lock para o parceiro: $idParceiro. Operação cancelada.")
                return false
            }
            
            try {
                val parceiro = parceiroRepositorio.buscarPorId(idParceiro)
                if (parceiro == null) {
                    logger.error("Parceiro não encontrado: $idParceiro")
                    return false
                }

                if (parceiro.saldoCredito < valor) {
                    logger.error("Saldo insuficiente. Saldo atual: ${parceiro.saldoCredito}, Valor solicitado: $valor")
                    return false
                }

                val idempotencyKeyFinal = idempotencyKey ?: UUID.randomUUID().toString()
                
                try {
                    val transacao = transacaoServico.criarTransacao(
                        idParceiro = idParceiro,
                        tipo = TipoTransacao.DEBITO,
                        valor = valor,
                        descricao = descricao,
                        idempotencyKey = idempotencyKeyFinal
                    )

                    try {
                        val novoSaldo = parceiro.saldoCredito.subtract(valor)
                        
                        try {
                            parceiroRepositorio.atualizarSaldo(idParceiro, novoSaldo)
                        } catch (e: OptimisticLockingFailureException) {
                            logger.warn("Conflito de versão ao atualizar saldo. Tentando novamente.")
                            val parceiroAtualizado = parceiroRepositorio.buscarPorId(idParceiro)
                            if (parceiroAtualizado != null) {
                                if (parceiroAtualizado.saldoCredito < valor) {
                                    throw IllegalStateException("Saldo insuficiente durante retry")
                                }
                                val novoSaldoAtualizado = parceiroAtualizado.saldoCredito.subtract(valor)
                                parceiroRepositorio.atualizarSaldo(idParceiro, novoSaldoAtualizado)
                            } else {
                                throw IllegalStateException("Parceiro não encontrado durante retry")
                            }
                        }

                        transacaoServico.atualizarStatusTransacao(transacao.id, StatusTransacao.CONCLUIDA)

                        logger.info("Créditos consumidos com sucesso: $valor para parceiro: $idParceiro")
                        return true
                    } catch (e: Exception) {
                        logger.error("Erro ao processar consumo de créditos: ${e.message}")
                        
                        try {
                            transacaoServico.atualizarStatusTransacao(transacao.id, StatusTransacao.AGUARDANDO_RECONCILIACAO)
                            logger.info("Transação ${transacao.id} movida para reconciliação")
                        } catch (ex: Exception) {
                            logger.error("Erro ao mover transação para reconciliação: ${ex.message}")
                        }
                        
                        return false
                    }
                } catch (e: Exception) {
                    logger.error("Erro ao criar transação para consumo de créditos: ${e.message}")
                    return false
                }
            } finally {
                if (lock.isHeldByCurrentThread) {
                    lock.unlock()
                    logger.debug("Lock liberado para parceiro: $idParceiro")
                }
            }
        } catch (e: Exception) {
            logger.error("Erro ao processar lock para consumo de créditos: ${e.message}")
            return false
        }
    }

    fun listarParceiros(): List<Parceiro> {
        return parceiroRepositorio.listarTodos()
    }
}