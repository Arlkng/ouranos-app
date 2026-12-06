package com.ouranos.app.ui

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream

/** Lit un fichier choisi par l'utilisateur, en refusant ceux qui dépassent [max] octets. */
fun readLimited(context: Context, uri: Uri, max: Long): ByteArray =
    context.contentResolver.openInputStream(uri)!!.use { input ->
        val buf = ByteArrayOutputStream()
        val chunk = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(chunk)
            if (n < 0) break
            buf.write(chunk, 0, n)
            require(buf.size() <= max) { "Fichier trop volumineux" }
        }
        buf.toByteArray()
    }
