package com.x500x.cursimple.app.guide

import androidx.compose.runtime.Composable

@Composable
internal fun FirstRunPermissionsPage(onContinue: () -> Unit) {
    FirstRunPageDialog(onDismiss = onContinue) {
        FirstRunCorePermissionsCard(onContinue = onContinue)
    }
}
