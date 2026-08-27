package com.gs.lib_base.network

import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

fun LifecycleOwner.launchNetworkRequest(
    block: suspend CoroutineScope.() -> Unit
): Job = lifecycleScope.launch(block = block)
