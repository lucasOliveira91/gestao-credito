package com.example.gestao_credito.infraestrutura.adaptadores.rest

import com.example.gestao_credito.dominio.portas.ParceiroServico
import com.example.gestao_credito.infraestrutura.adaptadores.rest.dto.*
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/api/parceiros")
@Tag(name = "Parceiros", description = "API para gerenciamento de parceiros e seus créditos")
class ParceiroController(private val parceiroServico: ParceiroServico) {

    private val logger = LoggerFactory.getLogger(javaClass)

    @PostMapping
    @Operation(summary = "Criar um novo parceiro", description = "Cria um novo parceiro com as informações fornecidas")
    @ApiResponses(value = [
        ApiResponse(responseCode = "201", description = "Parceiro criado com sucesso"),
        ApiResponse(responseCode = "400", description = "Dados inválidos fornecidos")
    ])
    fun criarParceiro(@RequestBody request: CriarParceiroRequest): ResponseEntity<ParceiroResponse> {
        logger.info("Recebida requisição para criar parceiro: ${request.nome}")
        
        val parceiro = parceiroServico.criarParceiro(request.toDomain())
        
        return ResponseEntity.status(HttpStatus.CREATED).body(parceiro.toResponse())
    }

    @GetMapping("/{id}")
    @Operation(summary = "Buscar parceiro por ID", description = "Retorna as informações de um parceiro específico")
    @ApiResponses(value = [
        ApiResponse(responseCode = "200", description = "Parceiro encontrado com sucesso"),
        ApiResponse(responseCode = "404", description = "Parceiro não encontrado")
    ])
    fun buscarParceiro(@PathVariable id: String): ResponseEntity<ParceiroResponse> {
        logger.info("Recebida requisição para buscar parceiro: $id")
        
        val parceiro = parceiroServico.buscarParceiro(id)
        
        return if (parceiro != null) {
            ResponseEntity.ok(parceiro.toResponse())
        } else {
            ResponseEntity.notFound().build()
        }
    }

    @GetMapping
    @Operation(summary = "Listar todos os parceiros", description = "Retorna uma lista com todos os parceiros cadastrados")
    @ApiResponses(value = [
        ApiResponse(responseCode = "200", description = "Lista de parceiros retornada com sucesso")
    ])
    fun listarParceiros(): ResponseEntity<List<ParceiroResponse>> {
        logger.info("Recebida requisição para listar todos os parceiros")
        
        val parceiros = parceiroServico.listarParceiros()
        
        return ResponseEntity.ok(parceiros.map { it.toResponse() })
    }

    @GetMapping("/{id}/saldo")
    @Operation(summary = "Consultar saldo de créditos", description = "Retorna o saldo atual de créditos do parceiro")
    @ApiResponses(value = [
        ApiResponse(responseCode = "200", description = "Saldo consultado com sucesso"),
        ApiResponse(responseCode = "404", description = "Parceiro não encontrado")
    ])
    fun consultarSaldo(@PathVariable id: String): ResponseEntity<SaldoResponse> {
        logger.info("Recebida requisição para consultar saldo do parceiro: $id")
        
        val saldo = parceiroServico.consultarSaldo(id)
        
        return if (saldo != null) {
            ResponseEntity.ok(SaldoResponse(id, saldo))
        } else {
            ResponseEntity.notFound().build()
        }
    }

    @PostMapping("/{id}/creditos")
    @Operation(summary = "Adicionar créditos", description = "Adiciona créditos à conta do parceiro")
    @ApiResponses(value = [
        ApiResponse(responseCode = "200", description = "Créditos adicionados com sucesso"),
        ApiResponse(responseCode = "400", description = "Não foi possível adicionar créditos"),
        ApiResponse(responseCode = "404", description = "Parceiro não encontrado"),
        ApiResponse(responseCode = "500", description = "Erro interno ao processar a requisição")
    ])
    fun adicionarCreditos(
        @PathVariable id: String,
        @RequestBody request: AdicionarCreditosRequest
    ): ResponseEntity<Any> {
        logger.info("Recebida requisição para adicionar créditos ao parceiro: $id, valor: ${request.valor}")
        
        val resultado = parceiroServico.adicionarCreditos(
            idParceiro = id,
            valor = request.valor,
            descricao = request.descricao,
            idempotencyKey = request.idempotencyKey
        )
        
        return if (resultado) {
            val saldo = parceiroServico.consultarSaldo(id)
            if (saldo != null) {
                ResponseEntity.ok(SaldoResponse(id, saldo))
            } else {
                ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(
                    mapOf("mensagem" to "Operação realizada, mas não foi possível obter o saldo atualizado")
                )
            }
        } else {
            ResponseEntity.badRequest().body(
                mapOf("mensagem" to "Não foi possível adicionar créditos")
            )
        }
    }

    @PostMapping("/{id}/debitos")
    @Operation(summary = "Consumir créditos", description = "Consome créditos da conta do parceiro")
    @ApiResponses(value = [
        ApiResponse(responseCode = "200", description = "Créditos consumidos com sucesso"),
        ApiResponse(responseCode = "400", description = "Não foi possível consumir créditos (saldo insuficiente ou valor inválido)"),
        ApiResponse(responseCode = "404", description = "Parceiro não encontrado"),
        ApiResponse(responseCode = "500", description = "Erro interno ao processar a requisição")
    ])
    fun consumirCreditos(
        @PathVariable id: String,
        @RequestBody request: ConsumirCreditosRequest
    ): ResponseEntity<Any> {
        logger.info("Recebida requisição para consumir créditos do parceiro: $id, valor: ${request.valor}")
        
        val resultado = parceiroServico.consumirCreditos(
            idParceiro = id,
            valor = request.valor,
            descricao = request.descricao,
            idempotencyKey = request.idempotencyKey
        )
        
        return if (resultado) {
            val saldo = parceiroServico.consultarSaldo(id)
            if (saldo != null) {
                ResponseEntity.ok(SaldoResponse(id, saldo))
            } else {
                ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(
                    mapOf("mensagem" to "Operação realizada, mas não foi possível obter o saldo atualizado")
                )
            }
        } else {
            ResponseEntity.badRequest().body(
                mapOf("mensagem" to "Não foi possível consumir créditos. Verifique o saldo disponível.")
            )
        }
    }
}