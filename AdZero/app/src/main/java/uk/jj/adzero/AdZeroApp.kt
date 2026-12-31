// SPDX-License-Identifier: GPL-3.0-only
// AdZero – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.adzero

import android.app.Application

/** Makes the wording ready before any screen, service, tile or widget starts. */
class AdZeroApp:Application(){override fun onCreate(){super.onCreate();Str.init(this)}}
