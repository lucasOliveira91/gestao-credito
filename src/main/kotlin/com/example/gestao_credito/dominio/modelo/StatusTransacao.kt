package com.example.gestao_credito.dominio.modelo

enum class StatusTransacao {
    PENDENTE,
    CONCLUIDA,
    FALHA,
    AGUARDANDO_RECONCILIACAO,
    EM_PROCESSAMENTO_DLQ
}