package com.example.gestao_credito.dominio.portas

import com.example.gestao_credito.config.RabbitMQConfig
import com.example.gestao_credito.dominio.modelo.NotificacaoMensagem
import com.example.gestao_credito.dominio.modelo.TipoTransacao
import com.example.gestao_credito.dominio.modelo.Transacao
import org.slf4j.LoggerFactory
import org.springframework.amqp.AmqpException
import org.springframework.amqp.rabbit.core.RabbitTemplate
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import java.math.BigDecimal

@Service
class NotificacaoServico(
    private val rabbitTemplate: RabbitTemplate
) {
    private val logger = LoggerFactory.getLogger(javaClass)
    
    @Value("\${notificacao.valor.limite:1000.00}")
    private lateinit var valorLimite: BigDecimal
    
    fun notificarTransacao(transacao: Transacao): Boolean {
        logger.info("Enviando notificação para transação: ${transacao.id}")
        
        val mensagem = NotificacaoMensagem.fromTransacao(transacao)
        
        return try {
            rabbitTemplate.convertAndSend(
                RabbitMQConfig.NOTIFICACAO_EXCHANGE,
                RabbitMQConfig.NOTIFICACAO_ROUTING_KEY,
                mensagem
            )
            logger.info("Notificação enviada para fila de mensagens: ${transacao.id}")
            true
        } catch (e: AmqpException) {
            logger.error("Erro ao enviar notificação para fila: ${e.message}")
            false
        } catch (e: Exception) {
            logger.error("Erro inesperado ao enviar notificação: ${e.message}")
            false
        }
    }
    
    fun isTransacaoSignificativa(transacao: Transacao): Boolean {
        
        val limite = if (::valorLimite.isInitialized) valorLimite else BigDecimal("1000.00")
        
        if (transacao.tipo == TipoTransacao.DEBITO && transacao.valor.compareTo(limite) >= 0) {
            return true
        }
        
        if (transacao.tipo == TipoTransacao.CREDITO && transacao.valor.compareTo(limite.multiply(BigDecimal("2"))) >= 0) {
            return true
        }
        
        return false
    }
}