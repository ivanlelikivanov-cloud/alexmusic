package com.alexmusic.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * Test Application class for Hilt-instrumented tests.
 * Referenced by HiltTestRunner.
 */
@HiltAndroidApp
class HiltTestApplication : Application()
