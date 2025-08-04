package com.example.gestao_credito.infraestrutura.adaptadores.repositorios

import com.example.gestao_credito.dominio.modelo.Parceiro
import com.example.gestao_credito.dominio.portas.ParceiroRepositorio
import org.springframework.data.mongodb.core.MongoTemplate
import org.springframework.data.mongodb.core.query.Criteria
import org.springframework.data.mongodb.core.query.Query
import org.springframework.data.mongodb.core.query.Update
import org.springframework.data.mongodb.repository.MongoRepository
import org.springframework.stereotype.Repository
import java.math.BigDecimal

interface ParceiroMongoRepository : MongoRepository<Parceiro, String>

@Repository
class ParceiroRepositorioMongo(
    private val parceiroMongoRepository: ParceiroMongoRepository,
    private val mongoTemplate: MongoTemplate
) : ParceiroRepositorio {

    override fun buscarPorId(id: String): Parceiro? {
        return parceiroMongoRepository.findById(id).orElse(null)
    }

    override fun salvar(parceiro: Parceiro): Parceiro {
        return parceiroMongoRepository.save(parceiro)
    }

    override fun atualizarSaldo(id: String, novoSaldo: BigDecimal): Parceiro? {
        val query = Query(Criteria.where("_id").`is`(id))
        val update = Update().set("saldoCredito", novoSaldo)
        
        mongoTemplate.updateFirst(query, update, Parceiro::class.java)
        
        return buscarPorId(id)
    }

    override fun listarTodos(): List<Parceiro> {
        return parceiroMongoRepository.findAll()
    }
}