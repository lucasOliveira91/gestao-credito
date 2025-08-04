package com.example.gestao_credito.dominio.modelo

import java.math.BigDecimal
import java.time.LocalDateTime

data class NotificacaoMensagem(
    val transacaoId: String,
    val idParceiro: String,
    val tipo: TipoTransacao,
    val valor: BigDecimal,
    val descricao: String,
    val dataHora: LocalDateTime,
    val idempotencyKey: String? = null
) {
    companion object {
        fun fromTransacao(transacao: Transacao): NotificacaoMensagem {
            return NotificacaoMensagem(
                transacaoId = transacao.id,
                idParceiro = transacao.idParceiro,
                tipo = transacao.tipo,
                valor = transacao.valor,
                descricao = transacao.descricao,
                dataHora = transacao.dataHora,
                idempotencyKey = transacao.idempotencyKey
            )
        }
    }
}