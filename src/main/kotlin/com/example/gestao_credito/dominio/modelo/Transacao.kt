package com.example.gestao_credito.dominio.modelo

import org.springframework.data.annotation.Id
import org.springframework.data.annotation.Version
import org.springframework.data.mongodb.core.index.Indexed
import org.springframework.data.mongodb.core.mapping.Document
import java.math.BigDecimal
import java.time.LocalDateTime

@Document(collection = "transacoes")
data class Transacao(
    @Id
    val id: String,
    
    @Indexed
    val idParceiro: String,
    
    val tipo: TipoTransacao,
    
    val valor: BigDecimal,
    
    val descricao: String,
    
    val dataHora: LocalDateTime = LocalDateTime.now(),
    
    var status: StatusTransacao = StatusTransacao.PENDENTE,
    
    @Indexed(unique = true)
    val idempotencyKey: String? = null,
    
    var tentativasReconciliacao: Int = 0,
    
    var ultimoErro: String? = null,
    
    var ultimaTentativaReconciliacao: LocalDateTime? = null,
    
    var dataEntradaDLQ: LocalDateTime? = null,
    
    @Version
    var version: Long = 0
)