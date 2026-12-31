package com.looi.app.robot

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider

class LooiFaceStateProvider : PreviewParameterProvider<LooiFaceState> {
    override val values: Sequence<LooiFaceState> = LooiFaceState.entries.asSequence()
}

@Preview(
    name = "Rosto LOOI 800x360",
    widthDp = 800,
    heightDp = 360,
    showBackground = true,
    backgroundColor = 0xFF040405
)
@Composable
private fun LooiFaceStatePreview(
    @PreviewParameter(LooiFaceStateProvider::class) state: LooiFaceState
) {
    LooiFaceStage(
        state = state,
        amplitude = if (state == LooiFaceState.FALANDO) 0.65f else 0f,
        subtitle = when (state) {
            LooiFaceState.FALANDO -> "Oi! Eu sou a LOOI. Estou aqui com você."
            LooiFaceState.OUVINDO -> "Estou ouvindo... pode falar!"
            LooiFaceState.PENSANDO -> "Deixa eu pensar um pouquinho..."
            else -> null
        },
        micActive = state == LooiFaceState.OUVINDO ||
            state == LooiFaceState.PENSANDO ||
            state == LooiFaceState.FALANDO,
        modifier = Modifier.fillMaxSize()
    )
}
