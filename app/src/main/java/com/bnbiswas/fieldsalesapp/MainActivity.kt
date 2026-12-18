package com.bnbiswas.fieldsalesapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.bnbiswas.fieldsalesapp.core.ui.theme.FieldSalesTheme
import com.bnbiswas.fieldsalesapp.navigation.FieldSalesNavGraph
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FieldSalesTheme {
                FieldSalesNavGraph()
            }
        }
    }
}
