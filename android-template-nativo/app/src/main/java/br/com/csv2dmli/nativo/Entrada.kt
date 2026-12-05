package br.com.csv2dmli.nativo

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp

// Entrada em tela cheia, como o modal de detalhes do HTML no celular (#modal-detalhes com
// entrada.tmpl): no cabeçalho a categoria e o fechar; no rodapé o marcador de salvar e
// anterior/próxima; no corpo o verbete. Um termo relacionado troca o verbete aberto.

@Composable
fun TelaEntrada(
    e: Entrada,
    sequencia: List<Entrada>,
    detalhes: Boolean,
    salvo: Boolean,
    alternarSalvo: () -> Unit,
    acoes: AcoesMidia,
    navegar: (Tela) -> Unit,
    trocar: (String) -> Unit,
    fechar: () -> Unit,
) {
    val p = LocalPaleta.current
    val indice = sequencia.indexOfFirst { it.chave == e.chave }
    val anterior = sequencia.getOrNull(indice - 1)?.takeIf { indice > 0 }
    val proxima = sequencia.getOrNull(indice + 1)?.takeIf { indice >= 0 }
    // Cada entrada começa do topo
    val rolagem = remember(e.chave) { ScrollState(0) }
    fun ir(outra: Entrada) {
        acoes.pararTudo()
        trocar(outra.chave)
    }

    Column(Modifier.fillMaxSize().background(p.fundo)) {
        CabecalhoJanela(fechar) {
            if (e.trilhaCategoria.isNotBlank()) Etiqueta(e.trilhaCategoria)
        }
        Box(Modifier.weight(1f)) {
            Verbete(
                e, LugarVerbete.ABERTO, detalhes, mostrarCategoria = false, acoes = acoes, navegar = navegar,
                abrirRelacao = { id -> acoes.pararTudo(); trocar(id) },
                modifier = Modifier.fillMaxSize().verticalScroll(rolagem).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
            )
            PlayerFlutuante(acoes, Modifier.matchParentSize())
        }
        // .modal-rodape: salvar à esquerda, anterior/próxima à direita
        Row(
            Modifier.fillMaxWidth().background(p.superficie)
                .drawBehind { drawLine(p.borda, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
                .navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BotaoJanela(
                if (salvo) Icones.SalvoMarcado else Icones.Salvo,
                if (salvo) "Remover dos salvos" else "Salvar item",
                ativo = salvo, onClick = alternarSalvo,
            )
            Spacer(Modifier.weight(1f))
            BotaoJanela(Icones.Voltar, "Item anterior", habilitado = anterior != null) { anterior?.let(::ir) }
            BotaoJanela(Icones.Avancar, "Próximo item", habilitado = proxima != null) { proxima?.let(::ir) }
        }
    }
}
