package br.com.csv2dmli.nativo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Tela "Categorias" do HTML no celular (.tela-categorias, renderizarCategoriasLista): tocar no
// nome leva até a categoria na lista; o funil ao lado filtra (ou desfaz o filtro). Em "A a Z",
// a mesma tela lista as letras ("Letras (A–Z)").

/** Linha da árvore: nome, caminho sem "Geral" ("Animais|Aves") e nível. */
private data class NoCategoria(val nome: String, val caminho: String, val nivel: Int)

/** Árvore de campos e subcampos do dicionário inteiro (arvoreSemantica do HTML). */
private fun arvoreCategorias(entradas: List<Entrada>, ordemCategorias: List<String>): List<NoCategoria> {
    class No { val filhos = HashMap<String, No>() }
    val raiz = No()
    entradas.forEach { e ->
        var no = raiz
        (listOf(e.categoria) + e.subcategorias).map { it.trim() }.filter { it.isNotEmpty() && it != "Geral" }.forEach { v ->
            no = no.filhos.getOrPut(v) { No() }
        }
    }
    val linhas = ArrayList<NoCategoria>()
    fun percorrer(no: No, nivel: Int, caminho: String) {
        val comparador: Comparator<in String> = if (nivel == 0) comparadorCampos(ordemCategorias) else colador
        no.filhos.keys.sortedWith(comparador).forEach { nome ->
            val atual = if (caminho.isEmpty()) nome else "$caminho|$nome"
            linhas.add(NoCategoria(nome, atual, nivel))
            percorrer(no.filhos.getValue(nome), nivel + 1, atual)
        }
    }
    percorrer(raiz, 0, "")
    return linhas
}

/**
 * @param letras letras com resultados, em "A a Z"
 * @param atual filtro em uso (nome da categoria ou letra)
 * @param irPara leva até a categoria ("" = topo)
 * @param filtrar filtra pelo nome ("" desfaz)
 */
@Composable
fun TelaCategorias(
    dic: Dicionario,
    organizarAZ: Boolean,
    letras: List<String>,
    atual: String,
    temFiltro: Boolean,
    fechar: () -> Unit,
    irPara: (String) -> Unit,
    filtrar: (String) -> Unit,
    limpar: () -> Unit,
) {
    val p = LocalPaleta.current
    val arvore = remember(dic) { arvoreCategorias(dic.entradas, dic.config.ordemCategorias) }
    val linhas = if (organizarAZ) letras.map { NoCategoria(it, it, 0) } else arvore
    val titulo = if (organizarAZ) "Letras (A–Z)" else "Categorias"
    Column(Modifier.fillMaxSize().background(p.fundo)) {
        Row(
            Modifier.fillMaxWidth().background(p.superficie)
                .drawBehind { drawLine(p.borda, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
                .statusBarsPadding().heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(titulo, color = p.texto, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).semantics { heading() })
            BotaoIcone(Icones.Fechar, "Fechar categorias", p.texto, onClick = fechar)
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 8.dp, bottom = 40.dp)) {
            // Primeira linha: volta ao topo; com filtro ativo, vira "Limpar filtro"
            item(key = "primeira") {
                if (temFiltro) {
                    LinhaNome("Limpar filtro", 0, filtrada = false, icone = true, separador = true, onClick = limpar)
                } else {
                    LinhaNome(if (organizarAZ) "Todas as letras" else "Todas as categorias", 0, filtrada = false, separador = true) { irPara("") }
                }
            }
            items(linhas.size, key = { "c:" + linhas[it].caminho }) { i ->
                val no = linhas[i]
                val filtrada = no.nome == atual
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min)
                        .background(if (filtrada) p.primariaClara else Color.Transparent)
                        .drawBehind { drawLine(p.borda, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) },
                ) {
                    Box(Modifier.weight(1f)) { LinhaNome(no.nome, no.nivel, filtrada, separador = false) { irPara(no.caminho) } }
                    Funil(no.nome, filtrada) { filtrar(if (filtrada) "" else no.nome) }
                }
            }
        }
        Box(Modifier.navigationBarsPadding())
    }
}

/** .categoria-linha: nível 0 em destaque na primária, subníveis recuados 18 px por nível. */
@Composable
private fun LinhaNome(
    nome: String, nivel: Int, filtrada: Boolean, icone: Boolean = false, separador: Boolean, onClick: () -> Unit,
) {
    val p = LocalPaleta.current
    val interacao = remember { MutableInteractionSource() }
    val pressionado by interacao.collectIsPressedAsState()
    val destaque = filtrada || nivel == 0 || icone
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .background(if (pressionado) p.superficie2 else Color.Transparent)
            .then(
                if (separador) Modifier.drawBehind { drawLine(p.borda, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
                else Modifier,
            )
            .clickable(interacao, indication = null, role = Role.Button, onClick = onClick)
            .padding(start = (20 + nivel * 18).dp, end = 20.dp, top = 15.dp, bottom = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icone) Box(Modifier.padding(end = 8.dp)) { Icone(Icones.Fechar, p.primaria, 18.dp) }
        Text(
            nome, color = if (destaque) p.primaria else p.texto, fontSize = 16.sp,
            fontWeight = if (destaque) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

/** .categoria-filtrar: funil de 52 px com borda à esquerda; preenchido quando é o filtro em uso. */
@Composable
private fun Funil(nome: String, filtrada: Boolean, onClick: () -> Unit) {
    val p = LocalPaleta.current
    val interacao = remember { MutableInteractionSource() }
    val pressionado by interacao.collectIsPressedAsState()
    Box(
        Modifier.width(52.dp).fillMaxHeight()
            .background(if (pressionado) p.superficie2 else Color.Transparent)
            .drawBehind { drawLine(p.borda, Offset.Zero, Offset(0f, size.height), 1.dp.toPx()) }
            .clickable(interacao, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Filtrar por $nome"; selected = filtrada },
        contentAlignment = Alignment.Center,
    ) {
        Icone(if (filtrada) Icones.FiltroAtivo else Icones.Filtro, if (filtrada) p.primaria else p.textoSecundario, 22.dp)
    }
}
