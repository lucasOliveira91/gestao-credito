package com.example.gestao_credito.infraestrutura.adaptadores.mensageria

import com.example.gestao_credito.config.RabbitMQConfig
import com.example.gestao_credito.dominio.modelo.NotificacaoMensagem
import io.github.resilience4j.circuitbreaker.CircuitBreaker
import io.github.resilience4j.reactor.circuitbreaker.operator.CircuitBreakerOperator
import io.github.resilience4j.reactor.retry.RetryOperator
import io.github.resilience4j.retry.Retry
import org.slf4j.LoggerFactory
import org.springframework.amqp.AmqpRejectAndDontRequeueException
import org.springframework.amqp.core.Message
import org.springframework.amqp.rabbit.annotation.RabbitListener
import org.springframework.amqp.rabbit.core.RabbitTemplate
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.WebClientResponseException
import org.springframework.web.reactive.function.client.bodyToMono
import reactor.core.publisher.Mono
import java.time.Duration

@Component
class NotificacaoConsumer(
    private val webClient: WebClient,
    private val rabbitTemplate: RabbitTemplate,
    @Qualifier("notificacaoCircuitBreaker")
    private val circuitBreaker: CircuitBreaker,
    @Qualifier("notificacaoRetry")
    private val retry: Retry
) {
    private val logger = LoggerFactory.getLogger(javaClass)
    
    @Value("\${notificacao.servico.url:http://wiremock:8080/api/notificacoes}")
    private lateinit var notificacaoServicoUrl: String
    
    @Value("\${notificacao.test.scenario:}")
    private var testScenario: String = ""
    
    @RabbitListener(queues = [RabbitMQConfig.NOTIFICACAO_QUEUE])
    fun processarNotificacao(mensagem: NotificacaoMensagem) {
        logger.info("Recebida notificação para transação: ${mensagem.transacaoId}")
        
        try {
            enviarNotificacao(mensagem, testScenario)
                .transform(CircuitBreakerOperator.of(circuitBreaker))
                .transform(RetryOperator.of(retry))
                .doOnSuccess { response ->
                    logger.info("Notificação enviada com sucesso para transação: ${mensagem.transacaoId}, resposta: $response")
                }
                .doOnError { e ->
                    logger.error("Falha ao enviar notificação para transação: ${mensagem.transacaoId}, erro: ${e.message}")
                    throw AmqpRejectAndDontRequeueException("Falha ao enviar notificação: ${e.message}", e)
                }
                .block()
        } catch (e: Exception) {
            logger.error("Erro ao processar notificação: ${e.message}")
            
            if (circuitBreaker.state == CircuitBreaker.State.OPEN) {
                logger.warn("Circuit breaker está aberto. Serviço de notificação pode estar indisponível.")
            }
            
            throw AmqpRejectAndDontRequeueException("Erro ao processar notificação: ${e.message}", e)
        }
    }
    
    @RabbitListener(queues = [RabbitMQConfig.NOTIFICACAO_DLQ])
    fun processarNotificacaoDLQ(message: Message) {
        try {
            val mensagem = rabbitTemplate.messageConverter.fromMessage(message) as NotificacaoMensagem
            logger.info("Processando mensagem da DLQ para transação: ${mensagem.transacaoId}")
            
            if (circuitBreaker.state == CircuitBreaker.State.OPEN) {
                logger.warn("Circuit breaker está aberto. Adiando reenvio da notificação: ${mensagem.transacaoId}")
                return
            }
            
            logger.info("Mensagem da DLQ processada: ${mensagem.transacaoId}")
            
            try {
                enviarNotificacao(mensagem, "")
                    .transform(CircuitBreakerOperator.of(circuitBreaker))
                    .doOnSuccess { response ->
                        logger.info("Reenvio da DLQ bem-sucedido para transação: ${mensagem.transacaoId}, resposta: $response")
                    }
                    .doOnError { e ->
                        logger.error("Falha no reenvio da DLQ para transação: ${mensagem.transacaoId}, erro: ${e.message}")
                    }
                    .block()
            } catch (e: Exception) {
                logger.error("Erro no reenvio da DLQ: ${e.message}")
            }
        } catch (e: Exception) {
            logger.error("Erro ao processar mensagem da DLQ: ${e.message}")
        }
    }
    
    private fun enviarNotificacao(mensagem: NotificacaoMensagem, scenario: String): Mono<Map<String, Any>> {
        val requestSpec = webClient.post()
            .uri(notificacaoServicoUrl)
            .bodyValue(mapOf(
                "transacaoId" to mensagem.transacaoId,
                "idParceiro" to mensagem.idParceiro,
                "tipo" to mensagem.tipo,
                "valor" to mensagem.valor,
                "descricao" to mensagem.descricao,
                "dataHora" to mensagem.dataHora.toString(),
                "idempotencyKey" to mensagem.idempotencyKey
            ))
        
        if (scenario.isNotEmpty()) {
            logger.info("Adicionando header de cenário de teste: $scenario")
            requestSpec.header("x-scenario-test", scenario)
        }
        
        return requestSpec.retrieve()
            .bodyToMono<Map<String, Any>>()
            .onErrorResume(WebClientResponseException::class.java) { e ->
                logger.error("Erro HTTP ${e.statusCode} ao enviar notificação: ${e.responseBodyAsString}")
                Mono.error(e)
            }
    }
}