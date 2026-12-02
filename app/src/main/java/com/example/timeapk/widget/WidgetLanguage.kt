package com.example.timeapk.widget

import android.content.Context
import com.example.timeapk.LocaleUtils

internal fun widgetLanguageContext(context: Context): Context = LocaleUtils.localizedContext(context)
