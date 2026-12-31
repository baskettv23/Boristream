package com.boristream.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.boristream.app.ui.Raiz
import com.boristream.app.ui.Tema
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        (application as App).primera = this
        setContent { Tema { Raiz() } }
    }

    override fun onStop() { super.onStop(); (application as App).let { a -> a.alcance.launch { a.posters.guardar() } } }
    override fun onDestroy() {
        (application as App).let { if (it.primera === this) it.primera = null }
        super.onDestroy()
    }
}
