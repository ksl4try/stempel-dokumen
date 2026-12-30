package com.stempeldokumen.app.ui

import androidx.activity.ComponentActivity

/**
 * Empty host activity used only by debug instrumentation tests (T-503) so Compose UI tests can
 * drive [StampApp] with fake picker/exporter and simulate configuration changes without
 * recreating the real [com.stempeldokumen.app.MainActivity]. Debug-only; never part of release.
 */
class TestHostActivity : ComponentActivity()
