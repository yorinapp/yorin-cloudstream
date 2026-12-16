// zstd-kmp's Okio functions (com.squareup.zstd, Apache-2.0), for the Yorin extension host. Extensions keep caches
// and read data files in Zstandard through them; zstd-kmp is native code, which the iPhone runtime cannot load, so
// these run on aircompressor's pure-Java Zstandard.
@file:JvmName("OkioZstd")

package com.squareup.zstd.okio

import io.airlift.compress.zstd.ZstdInputStream
import io.airlift.compress.zstd.ZstdOutputStream
import okio.Sink
import okio.Source
import okio.buffer
import okio.sink
import okio.source

fun Sink.zstdCompress(): Sink = ZstdOutputStream(buffer().outputStream()).sink()

fun Source.zstdDecompress(): Source = ZstdInputStream(buffer().inputStream()).source()
