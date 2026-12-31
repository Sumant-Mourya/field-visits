package com.ganakya.fieldvisits.cloud

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.io.File

/** The real FileProvider only understands paths with forward slashes, so it fails on a Windows PC. */
@Implements(FileProvider::class)
class TestFileProvider {
    companion object {
        /** The last file given out, for a test that plays the camera app. */
        lateinit var lastFile: File

        @JvmStatic
        @Implementation
        fun getUriForFile(context: Context, authority: String, file: File): Uri {
            lastFile = file
            return Uri.parse("content://$authority/${file.name}")
        }
    }
}
