package androidshowcase.reflex.ui

import androidshowcase.reflex.R
import androidshowcase.reflex.shell.OfflineViewModel
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** The offline overlay: a popup in its own window, which neither back nor a tap outside closes. */
@Composable
fun OfflinePopup(viewModel: OfflineViewModel) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  if (!state.isOffline) return
  Dialog(
    onDismissRequest = {},
    properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
  ) {
    OfflineContent(state) { viewModel.send(it) }
  }
}

@Composable
fun OfflineContent(state: OfflineViewModel.State, onAction: (OfflineViewModel.Action) -> Unit) {
  // A retry that finds the device still offline shakes the card.
  val shake = remember { Animatable(0f) }
  LaunchedEffect(state.failedRetries) {
    if (state.failedRetries > 0) {
      for (offset in listOf(12f, -10f, 6f, -3f, 0f)) shake.animateTo(offset)
    }
  }
  Surface(
    modifier = Modifier.graphicsLayer { translationX = shake.value.dp.toPx() },
    shape = MaterialTheme.shapes.extraLarge,
    tonalElevation = 6.dp,
  ) {
    Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      Text(stringResource(R.string.offline_title), style = MaterialTheme.typography.titleLarge)
      Spacer(Modifier.height(8.dp))
      Text(
        stringResource(R.string.offline_message),
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
      )
      Spacer(Modifier.height(20.dp))
      Button(onClick = { onAction(OfflineViewModel.Action.Retry) }, enabled = !state.isRetrying) {
        Text(stringResource(R.string.offline_retry))
      }
    }
  }
}

@Preview
@Composable
private fun OfflineContentPreview() {
  OfflineContent(OfflineViewModel.State(isOffline = true)) {}
}
