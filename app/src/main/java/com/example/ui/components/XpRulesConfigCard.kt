package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BlackseaRepository
import com.example.data.GamificationRepository
import com.example.model.XpRuleConfig
import com.example.ui.theme.blackseaColors
import com.example.util.sanitizeUserErrorMessage
import kotlinx.coroutines.launch

@Composable
fun XpRulesConfigCard(
    repository: BlackseaRepository,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = MaterialTheme.blackseaColors
    val gamificationRepo = remember(repository) { GamificationRepository(repository) }
    val currentConfig by remember(gamificationRepo) { gamificationRepo.observeXpRuleConfig() }.collectAsState(initial = XpRuleConfig())

    var taskXp by remember { mutableStateOf(currentConfig.taskCompleted.toString()) }
    var projectXp by remember { mutableStateOf(currentConfig.projectContribution.toString()) }
    var trainingXp by remember { mutableStateOf(currentConfig.trainingCompleted.toString()) }
    var kbXp by remember { mutableStateOf(currentConfig.kbContentApproved.toString()) }
    var compXp by remember { mutableStateOf(currentConfig.competitionParticipation.toString()) }
    var eventXp by remember { mutableStateOf(currentConfig.eventParticipation.toString()) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(currentConfig) {
        taskXp = currentConfig.taskCompleted.toString()
        projectXp = currentConfig.projectContribution.toString()
        trainingXp = currentConfig.trainingCompleted.toString()
        kbXp = currentConfig.kbContentApproved.toString()
        compXp = currentConfig.competitionParticipation.toString()
        eventXp = currentConfig.eventParticipation.toString()
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("admin_xp_rules_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ext.cardBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("XP Puan Kuralları (Platform Yöneticisi)", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(
                text = "Seviye ve XP ödül değerlerini tüm platform için canlı olarak güncelleyebilirsiniz.",
                fontSize = 11.5.sp,
                color = ext.textSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                XpNumField("Görev XP", taskXp, { taskXp = it }, Modifier.weight(1f))
                XpNumField("Proje XP", projectXp, { projectXp = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                XpNumField("Eğitim XP", trainingXp, { trainingXp = it }, Modifier.weight(1f))
                XpNumField("Kütüphane XP", kbXp, { kbXp = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                XpNumField("Yarışma XP", compXp, { compXp = it }, Modifier.weight(1f))
                XpNumField("Etkinlik XP", eventXp, { eventXp = it }, Modifier.weight(1f))
            }
            Button(
                onClick = {
                    isSaving = true
                    scope.launch {
                        val updated = currentConfig.copy(
                            taskCompleted = taskXp.toIntOrNull() ?: currentConfig.taskCompleted,
                            projectContribution = projectXp.toIntOrNull() ?: currentConfig.projectContribution,
                            trainingCompleted = trainingXp.toIntOrNull() ?: currentConfig.trainingCompleted,
                            kbContentApproved = kbXp.toIntOrNull() ?: currentConfig.kbContentApproved,
                            competitionParticipation = compXp.toIntOrNull() ?: currentConfig.competitionParticipation,
                            eventParticipation = eventXp.toIntOrNull() ?: currentConfig.eventParticipation
                        )
                        val res = gamificationRepo.saveXpRuleConfig(updated)
                        isSaving = false
                        if (res.isSuccess) {
                            Toast.makeText(context, "XP kuralları güncellendi.", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(containerColor = ext.accentBlueSolid, contentColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("admin_save_xp_rules_button"),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(if (isSaving) "Kaydediliyor..." else "XP Kurallarını Kaydet", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun XpNumField(label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { next -> if (next.all { it.isDigit() } && next.length <= 3) onValueChange(next) },
        label = { Text(label, fontSize = 11.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}
