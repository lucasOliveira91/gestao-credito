package com.example.gestao_credito.infraestrutura.adaptadores.rest

import com.example.gestao_credito.dominio.portas.TransacaoServico
import com.example.gestao_credito.infraestrutura.adaptadores.rest.dto.*
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import org.slf4j.LoggerFactory
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import java.time.LocalDateTime

data class ReconciliarTransacoesResponse(
    val transacoesReconciliadas: Int,
    val dataHoraReconciliacao: LocalDateTime = LocalDateTime.now()
)

@RestController
@RequestMapping("/api/transacoes")
@Tag(name = "Transações", description = "API para gerenciamento de transações e histórico")
class TransacaoController(private val transacaoServico: TransacaoServico) {

    private val logger = LoggerFactory.getLogger(javaClass)

    @GetMapping("/{id}")
    @Operation(summary = "Buscar transação por ID", description = "Retorna os detalhes de uma transação específica")
    @ApiResponses(value = [
        ApiResponse(responseCode = "200", description = "Transação encontrada com sucesso"),
        ApiResponse(responseCode = "404", description = "Transação não encontrada")
    ])
    fun buscarTransacao(@PathVariable id: String): ResponseEntity<TransacaoResponse> {
        logger.info("Recebida requisição para buscar transação: $id")
        
        val transacao = transacaoServico.buscarTransacao(id)
        
        return if (transacao != null) {
            ResponseEntity.ok(transacao.toResponse())
        } else {
            ResponseEntity.notFound().build()
        }
    }

    @GetMapping("/parceiro/{idParceiro}")
    @Operation(summary = "Buscar histórico de transações por parceiro", 
               description = "Retorna o histórico completo de transações de um parceiro específico")
    @ApiResponses(value = [
        ApiResponse(responseCode = "200", description = "Histórico de transações retornado com sucesso"),
        ApiResponse(responseCode = "404", description = "Parceiro não encontrado")
    ])
    fun buscarHistoricoPorParceiro(@PathVariable idParceiro: String): ResponseEntity<HistoricoTransacoesResponse> {
        logger.info("Recebida requisição para buscar histórico de transações do parceiro: $idParceiro")
        
        val transacoes = transacaoServico.buscarHistoricoPorParceiro(idParceiro)
        
        return ResponseEntity.ok(transacoes.toHistoricoResponse(idParceiro))
    }

    @PostMapping("/pendentes/verificar")
    @Operation(summary = "Verificar transações pendentes", 
               description = "Executa o processo de verificação de transações pendentes e retorna o número de transações processadas")
    @ApiResponses(value = [
        ApiResponse(responseCode = "200", description = "Verificação concluída com sucesso"),
        ApiResponse(responseCode = "500", description = "Erro ao processar transações pendentes")
    ])
    fun verificarTransacoesPendentes(
        @RequestBody(required = false) request: VerificarTransacoesPendentesRequest?
    ): ResponseEntity<VerificarTransacoesPendentesResponse> {
        logger.info("Recebida requisição para verificar transações pendentes")
        
        val processadas = transacaoServico.verificarTransacoesPendentes()
        
        return ResponseEntity.ok(
            VerificarTransacoesPendentesResponse(
                transacoesProcessadas = processadas,
                dataHoraVerificacao = LocalDateTime.now()
            )
        )
    }
    
    @PostMapping("/reconciliar")
    @Operation(summary = "Reconciliar transações", 
               description = "Executa o processo de reconciliação de transações em DLQ e retorna o número de transações reconciliadas")
    @ApiResponses(value = [
        ApiResponse(responseCode = "200", description = "Reconciliação concluída com sucesso"),
        ApiResponse(responseCode = "500", description = "Erro ao reconciliar transações")
    ])
    fun reconciliarTransacoes(): ResponseEntity<ReconciliarTransacoesResponse> {
        logger.info("Recebida requisição para reconciliar transações")
        
        val reconciliadas = transacaoServico.reconciliarTransacoes()
        
        return ResponseEntity.ok(
            ReconciliarTransacoesResponse(
                transacoesReconciliadas = reconciliadas,
                dataHoraReconciliacao = LocalDateTime.now()
            )
        )
    }
}