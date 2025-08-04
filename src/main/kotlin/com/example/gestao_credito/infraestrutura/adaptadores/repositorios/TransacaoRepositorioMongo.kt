package com.example.gestao_credito.infraestrutura.adaptadores.repositorios

import com.example.gestao_credito.dominio.modelo.StatusTransacao
import com.example.gestao_credito.dominio.modelo.Transacao
import com.example.gestao_credito.dominio.portas.TransacaoRepositorio
import org.springframework.data.mongodb.core.MongoTemplate
import org.springframework.data.mongodb.core.query.Criteria
import org.springframework.data.mongodb.core.query.Query
import org.springframework.data.mongodb.core.query.Update
import org.springframework.data.mongodb.repository.MongoRepository
import org.springframework.stereotype.Repository
import java.time.LocalDateTime

interface TransacaoMongoRepository : MongoRepository<Transacao, String> {
    fun findByIdParceiro(idParceiro: String): List<Transacao>
    fun findByStatus(status: StatusTransacao): List<Transacao>
    fun findByIdempotencyKey(idempotencyKey: String): Transacao?
}

@Repository
class TransacaoRepositorioMongo(
    private val transacaoMongoRepository: TransacaoMongoRepository,
    private val mongoTemplate: MongoTemplate
) : TransacaoRepositorio {

    override fun salvar(transacao: Transacao): Transacao {
        return transacaoMongoRepository.save(transacao)
    }

    override fun buscarPorId(id: String): Transacao? {
        return transacaoMongoRepository.findById(id).orElse(null)
    }

    override fun buscarPorIdempotencyKey(idempotencyKey: String): Transacao? {
        return transacaoMongoRepository.findByIdempotencyKey(idempotencyKey)
    }

    override fun buscarPorParceiro(idParceiro: String): List<Transacao> {
        return transacaoMongoRepository.findByIdParceiro(idParceiro)
    }

    override fun buscarPorStatus(status: StatusTransacao): List<Transacao> {
        return transacaoMongoRepository.findByStatus(status)
    }

    override fun buscarTransacoesPendentesAntigas(antes: LocalDateTime): List<Transacao> {
        val query = Query(
            Criteria.where("status").`is`(StatusTransacao.PENDENTE)
                .and("dataHora").lt(antes)
        )
        return mongoTemplate.find(query, Transacao::class.java)
    }
    
    override fun buscarTransacoesAguardandoReconciliacao(maxTentativas: Int): List<Transacao> {
        val query = Query(
            Criteria.where("status").`is`(StatusTransacao.AGUARDANDO_RECONCILIACAO)
                .and("tentativasReconciliacao").lt(maxTentativas)
        )
        return mongoTemplate.find(query, Transacao::class.java)
    }

    override fun atualizarStatus(id: String, novoStatus: StatusTransacao): Transacao? {
        val query = Query(Criteria.where("_id").`is`(id))
        val update = Update().set("status", novoStatus)
        
        mongoTemplate.updateFirst(query, update, Transacao::class.java)
        
        return buscarPorId(id)
    }
    
    override fun atualizarTentativaReconciliacao(id: String, erro: String?): Transacao? {
        val query = Query(Criteria.where("_id").`is`(id))
        val update = Update()
            .inc("tentativasReconciliacao", 1)
            .set("ultimaTentativaReconciliacao", LocalDateTime.now())
        
        if (erro != null) {
            update.set("ultimoErro", erro)
        }
        
        mongoTemplate.updateFirst(query, update, Transacao::class.java)
        
        return buscarPorId(id)
    }
    
    override fun moverParaDLQ(id: String, erro: String?): Transacao? {
        val query = Query(Criteria.where("_id").`is`(id))
        val update = Update()
            .set("status", StatusTransacao.AGUARDANDO_RECONCILIACAO)
            .set("dataEntradaDLQ", LocalDateTime.now())
            .set("tentativasReconciliacao", 0)
        
        if (erro != null) {
            update.set("ultimoErro", erro)
        }
        
        mongoTemplate.updateFirst(query, update, Transacao::class.java)
        
        return buscarPorId(id)
    }
}