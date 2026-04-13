package com.example.russiantrainer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.russiantrainer.ui.TrainerApp
import com.example.russiantrainer.ui.TrainerViewModel
import com.example.russiantrainer.ui.theme.RussianTrainerTheme

class MainActivity : ComponentActivity() {
    private val viewModel by viewModels<TrainerViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RussianTrainerTheme {
                TrainerApp(viewModel = viewModel)
            }
        }
    }
}
