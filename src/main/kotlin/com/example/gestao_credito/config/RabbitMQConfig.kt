package com.example.gestao_credito.config

import org.springframework.amqp.core.Binding
import org.springframework.amqp.core.BindingBuilder
import org.springframework.amqp.core.DirectExchange
import org.springframework.amqp.core.Queue
import org.springframework.amqp.core.QueueBuilder
import org.springframework.amqp.rabbit.connection.ConnectionFactory
import org.springframework.amqp.rabbit.core.RabbitTemplate
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter
import org.springframework.amqp.support.converter.MessageConverter
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class RabbitMQConfig {

    companion object {
        const val NOTIFICACAO_EXCHANGE = "notificacao.exchange"
        
        const val NOTIFICACAO_QUEUE = "notificacao.queue"
        const val NOTIFICACAO_DLQ = "notificacao.dlq"
        
        const val NOTIFICACAO_ROUTING_KEY = "notificacao.send"
        
        const val DLX_EXCHANGE = "dlx.exchange"
    }

    @Bean
    fun notificacaoExchange(): DirectExchange {
        return DirectExchange(NOTIFICACAO_EXCHANGE)
    }

    @Bean
    fun dlxExchange(): DirectExchange {
        return DirectExchange(DLX_EXCHANGE)
    }

    @Bean
    fun notificacaoQueue(): Queue {
        return QueueBuilder.durable(NOTIFICACAO_QUEUE)
            .withArgument("x-dead-letter-exchange", DLX_EXCHANGE)
            .withArgument("x-dead-letter-routing-key", NOTIFICACAO_ROUTING_KEY)
            .build()
    }

    @Bean
    fun notificacaoDLQ(): Queue {
        return QueueBuilder.durable(NOTIFICACAO_DLQ).build()
    }

    @Bean
    fun notificacaoBinding(notificacaoQueue: Queue, notificacaoExchange: DirectExchange): Binding {
        return BindingBuilder.bind(notificacaoQueue)
            .to(notificacaoExchange)
            .with(NOTIFICACAO_ROUTING_KEY)
    }

    @Bean
    fun dlqBinding(notificacaoDLQ: Queue, dlxExchange: DirectExchange): Binding {
        return BindingBuilder.bind(notificacaoDLQ)
            .to(dlxExchange)
            .with(NOTIFICACAO_ROUTING_KEY)
    }

    @Bean
    fun jsonMessageConverter(): MessageConverter {
        return Jackson2JsonMessageConverter()
    }

    @Bean
    fun rabbitTemplate(connectionFactory: ConnectionFactory, jsonMessageConverter: MessageConverter): RabbitTemplate {
        val rabbitTemplate = RabbitTemplate(connectionFactory)
        rabbitTemplate.messageConverter = jsonMessageConverter
        return rabbitTemplate
    }
}