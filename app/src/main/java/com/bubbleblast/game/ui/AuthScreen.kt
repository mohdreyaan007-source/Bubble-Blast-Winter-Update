package com.bubbleblast.game.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bubbleblast.game.R
import com.bubbleblast.game.data.AccountManager

@Composable
fun AuthScreen(accountManager: AccountManager) {
    var isRegister by remember { mutableStateOf(false) }
    var id by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (loading) return
        loading = true
        error = null
        val done: (String?) -> Unit = { err ->
            loading = false
            error = err // success par currentId set ho chuka hota hai aur screen badal jaati hai
        }
        if (isRegister) accountManager.register(id, password, done)
        else accountManager.login(id, password, done)
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedBorderColor = Color(0xFFEC4899),
        unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
        focusedLabelColor = Color(0xFFF9A8D4),
        unfocusedLabelColor = Color.White.copy(alpha = 0.6f),
        cursorColor = Color(0xFFEC4899)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(R.drawable.logo),
            contentDescription = "Bubble Blast logo",
            modifier = Modifier.size(120.dp).clip(RoundedCornerShape(28.dp))
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "BUBBLE BLAST",
            fontSize = 32.sp,
            fontWeight = FontWeight.Black,
            color = Color.White,
            letterSpacing = 1.5.sp
        )
        Spacer(Modifier.height(4.dp))
        Text(
            if (isRegister) "Create your account" else "Login to continue your levels",
            color = Color(0xFFD8B4FE),
            fontSize = 14.sp
        )
        Spacer(Modifier.height(22.dp))

        // Login / Register tabs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            listOf(false to "LOGIN", true to "REGISTER").forEach { (reg, label) ->
                val selected = isRegister == reg
                Button(
                    onClick = { isRegister = reg; error = null },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selected) Color(0xFFEC4899) else Color.White.copy(alpha = 0.1f),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.weight(1f).height(46.dp)
                ) { Text(label, fontWeight = FontWeight.Bold) }
            }
        }
        Spacer(Modifier.height(16.dp))

        OutlinedTextField(
            value = id,
            onValueChange = { id = it.filter { c -> !c.isWhitespace() }.take(20) },
            label = { Text("ID") },
            singleLine = true,
            colors = fieldColors,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it.take(40) },
            label = { Text("Password") },
            singleLine = true,
            colors = fieldColors,
            shape = RoundedCornerShape(14.dp),
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            trailingIcon = {
                TextButton(onClick = { showPassword = !showPassword }) {
                    Text(if (showPassword) "HIDE" else "SHOW", color = Color(0xFFF9A8D4), fontSize = 12.sp)
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        if (!accountManager.firebaseReady) {
            Spacer(Modifier.height(12.dp))
            Text(AccountManager.NOT_READY, color = Color(0xFFFCA5A5), fontSize = 13.sp, textAlign = TextAlign.Center)
        }
        error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = Color(0xFFFCA5A5), fontSize = 13.sp, textAlign = TextAlign.Center)
        }

        Spacer(Modifier.height(18.dp))
        Button(
            onClick = { submit() },
            enabled = !loading && id.isNotBlank() && password.isNotEmpty(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEC4899)),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().height(54.dp)
        ) {
            if (loading) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
            } else {
                Text(if (isRegister) "CREATE ACCOUNT" else "LOGIN", fontSize = 16.sp, fontWeight = FontWeight.Black)
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "Remember your password — it cannot be reset.",
            color = Color.White.copy(alpha = 0.5f),
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
    }
}
