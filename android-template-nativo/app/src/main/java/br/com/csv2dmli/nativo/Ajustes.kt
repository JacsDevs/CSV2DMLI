package br.com.csv2dmli.nativo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

// Painel de Ajustes que sobe de baixo, como o #bottom-sheet-filtros do template HTML no celular:
// Filtros (campo semântico e classe, com "Aplicar filtros"), Exibição, Mídias e Sobre.

private const val ENDERECO_CSV2DMLI = "https://github.com/MPEG-Linguistica/CSV2RMD"

@Composable
fun PainelAjustes(
    dic: Dicionario,
    estado: EstadoPrincipal,
    midias: MidiasOffline,
    navegar: (Tela) -> Unit,
    abrirTema: () -> Unit,
    fechar: () -> Unit,
) {
    val p = LocalPaleta.current
    // As listas só valem ao tocar em "Aplicar filtros", como no HTML
    var campo by remember { mutableStateOf(estado.filtroCampo) }
    var classe by remember { mutableStateOf(estado.filtroClasse) }

    // .bottom-sheet: 86dvh, alça a 16px do topo, 12px até o primeiro grupo, 22px entre grupos, 28px embaixo
    Folha(
        "Ajustes", fechar, descricaoFechar = "Fechar ajustes", fundo = p.fundo, alturaMaxima = 0.86f,
        alcaTopo = 16.dp, aposCabecalho = 12.dp, espacoItens = 22.dp, espacoFinal = 28.dp, cabecalhoFixo = false,
    ) { fecharE ->
        Grupo("Filtros") {
            Seletor(campo, "Todos os campos semânticos", dic.campos, "Campo semântico") { campo = it }
            Seletor(classe, "Todas as classes", dic.classes, "Classe gramatical") { classe = it }
            Botao("Aplicar filtros", EstiloBotao.PRIMARIO, Modifier.fillMaxWidth()) {
                estado.filtroCampo = campo
                estado.filtroClasse = classe
                fecharE {}
            }
        }

        Grupo("Exibição") {
            LinhaSeta("Acessibilidade e tema") { fecharE(abrirTema) }
            // No modo Lista as colunas não têm efeito (#linha-densidade some)
            if (estado.aba != Aba.LISTA) {
                val rotulos = rotulosCards(LocalJanela.current.faixa.tablet)
                LinhaSheet(onClick = { estado.mudarColunas(if (estado.colunas == 1) 2 else 1) }) {
                    TextoLinha(rotulos.linha)
                    Text(if (estado.colunas == 2) rotulos.valor2 else rotulos.valor1, color = p.textoSecundario, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            LinhaCaixa("Organizar de A a Z", estado.organizarAZ) { estado.alternarOrganizarAZ() }
            LinhaCaixa("Ordenar pelo português", estado.ordenarTraducao) { estado.alternarOrdenarTraducao() }
            LinhaCaixa("Visualização completa", estado.detalhes) { estado.alternarDetalhes() }
        }

        // Só no app com mídias baixadas depois da instalação (#grupo-midias-offline)
        if (midias.ativo) {
            Grupo("Mídias") {
                val prontos = midias.pacotes.count { midias.baixado(it.nome) }
                LinhaSheet(onClick = { fecharE { navegar(Tela.Midias) } }) {
                    TextoLinha("Mídias offline")
                    Text("$prontos/${midias.pacotes.size}", color = p.textoSecundario, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Grupo("Sobre") {
            // Referências e Licença só aparecem quando o projeto tem (.btn-referencias, .btn-licenca)
            SecaoInfo.entries.filter {
                when (it) {
                    SecaoInfo.REFERENCIAS -> dic.config.temReferencias
                    SecaoInfo.LICENCA -> dic.config.licenca.existe
                    else -> true
                }
            }.forEach { secao -> LinhaSeta(secao.titulo) { fecharE { navegar(Tela.Info(secao)) } } }
        }

        Text(
            buildAnnotatedString {
                append("Feito com ")
                withLink(LinkAnnotation.Url(ENDERECO_CSV2DMLI, TextLinkStyles(SpanStyle(color = p.primaria, fontWeight = FontWeight.SemiBold)))) {
                    append("CSV2DMLI")
                }
            },
            color = p.textoSecundario, fontSize = 12.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** .sheet-grupo: rótulo (.sheet-label) e as linhas, 10 px entre elas. */
@Composable
private fun Grupo(rotulo: String, conteudo: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        RotuloGrupo(rotulo)
        conteudo()
    }
}

/** .linha-sheet com a seta à direita (abre outra janela). */
@Composable
private fun LinhaSeta(rotulo: String, onClick: () -> Unit) {
    val p = LocalPaleta.current
    LinhaSheet(onClick = onClick) {
        TextoLinha(rotulo)
        Icone(Icones.Avancar, p.textoSecundario, 18.dp)
    }
}

/** .linha-sheet com caixa de marcar de 22 px na cor primária (accent-color). */
@Composable
private fun LinhaCaixa(rotulo: String, marcado: Boolean, alternar: () -> Unit) {
    val p = LocalPaleta.current
    val forma = RoundedCornerShape(Raios.normal)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(forma).background(p.superficie).border(1.dp, p.borda, forma)
            .toggleable(marcado, role = Role.Checkbox) { alternar() }.padding(horizontal = 17.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextoLinha(rotulo)
        val caixa = RoundedCornerShape(4.dp)
        Box(
            Modifier.size(22.dp).clip(caixa).background(if (marcado) p.primaria else p.superficie)
                .border(if (marcado) 0.dp else 2.dp, if (marcado) Color.Transparent else p.bordaForte, caixa),
            contentAlignment = Alignment.Center,
        ) {
            if (marcado) Text("✓", color = p.contraste, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Lista de escolha em pílula (.filtro-select). */
@Composable
private fun Seletor(valor: String, padrao: String, opcoes: List<String>, descricao: String, escolher: (String) -> Unit) {
    val p = LocalPaleta.current
    var aberto by remember { mutableStateOf(false) }
    val forma = RoundedCornerShape(50)
    Box {
        Row(
            Modifier.fillMaxWidth().clip(forma).background(p.superficie).border(1.dp, p.borda, forma)
                .clickable(role = Role.DropdownList) { aberto = true }
                .semantics { contentDescription = "$descricao: ${valor.ifEmpty { padrao }}" }
                // .filtro-select: padding 12px 40px 12px 16px, seta de 16px a 14px da direita, borda de 1px
                .padding(start = 17.dp, end = 15.dp, top = 13.dp, bottom = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // No toque o HTML usa no mínimo 16px (max(16px, 0.875rem)), senão o iOS amplia a página
            Text(
                valor.ifEmpty { padrao }, color = p.texto, fontSize = 16.sp, lineHeight = 1.55.em, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Icone(Icones.Chevron, p.textoSecundario, 16.dp)
        }
        DropdownMenu(
            expanded = aberto, onDismissRequest = { aberto = false },
            containerColor = p.superficie, modifier = Modifier.heightIn(max = 380.dp),
        ) {
            (listOf("") + opcoes).forEach { opcao ->
                val atual = opcao == valor
                DropdownMenuItem(
                    text = {
                        Text(
                            opcao.ifEmpty { padrao }, color = if (atual) p.primaria else p.texto,
                            fontWeight = if (atual) FontWeight.Bold else FontWeight.Normal, fontSize = 15.sp,
                        )
                    },
                    onClick = { escolher(opcao); aberto = false },
                )
            }
        }
    }
}
