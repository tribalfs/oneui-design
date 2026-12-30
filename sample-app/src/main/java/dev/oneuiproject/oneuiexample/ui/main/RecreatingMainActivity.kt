package dev.oneuiproject.oneuiexample.ui.main

import dagger.hilt.android.AndroidEntryPoint

/**
 * Same as [MainActivity] but declared in the manifest without `configChanges`,
 * so configuration changes recreate it.
 */
@AndroidEntryPoint
class RecreatingMainActivity : MainActivity()
