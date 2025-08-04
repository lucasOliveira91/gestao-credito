package com.example.gestao_credito.dominio.portas

import com.example.gestao_credito.dominio.modelo.Parceiro
import java.math.BigDecimal

interface ParceiroRepositorio {
    fun buscarPorId(id: String): Parceiro?
    fun salvar(parceiro: Parceiro): Parceiro
    fun atualizarSaldo(id: String, novoSaldo: BigDecimal): Parceiro?
    fun listarTodos(): List<Parceiro>
}