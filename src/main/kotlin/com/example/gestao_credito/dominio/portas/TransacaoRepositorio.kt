package com.example.gestao_credito.dominio.portas

import com.example.gestao_credito.dominio.modelo.StatusTransacao
import com.example.gestao_credito.dominio.modelo.Transacao
import java.time.LocalDateTime

interface TransacaoRepositorio {
    fun salvar(transacao: Transacao): Transacao
    fun buscarPorId(id: String): Transacao?
    fun buscarPorIdempotencyKey(idempotencyKey: String): Transacao?
    fun buscarPorParceiro(idParceiro: String): List<Transacao>
    fun buscarPorStatus(status: StatusTransacao): List<Transacao>
    fun buscarTransacoesPendentesAntigas(antes: LocalDateTime): List<Transacao>
    fun buscarTransacoesAguardandoReconciliacao(maxTentativas: Int): List<Transacao>
    fun atualizarStatus(id: String, novoStatus: StatusTransacao): Transacao?
    fun atualizarTentativaReconciliacao(id: String, erro: String?): Transacao?
    fun moverParaDLQ(id: String, erro: String?): Transacao?
}