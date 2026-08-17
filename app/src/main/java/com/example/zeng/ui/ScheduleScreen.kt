package com.example.zeng.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.zeng.data.BlockSchedule
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val dayLabels = mapOf(
    1 to "Mon", 2 to "Tue", 3 to "Wed", 4 to "Thu", 5 to "Fri", 6 to "Sat", 7 to "Sun"
)

private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a")

private fun formatTime(isoTime: String): String {
    return try {
        LocalTime.parse(isoTime).format(timeFormatter)
    } catch (e: Exception) {
        isoTime
    }
}

private fun formatTime(hour: Int, minute: Int): String {
    return LocalTime.of(hour, minute).format(timeFormatter)
}

@Composable
fun ScheduleScreen(viewModel: ZengViewModel) {
    val schedules by viewModel.schedules.collectAsState()
    var showDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Schedules", style = MaterialTheme.typography.headlineSmall)
            Button(onClick = { showDialog = true }) { Text("New") }
        }
        Spacer(modifier = Modifier.height(12.dp))

        if (schedules.isEmpty()) {
            Text("No schedules yet. Blocking will only happen when you turn on-demand blocking on.")
        }

        LazyColumn {
            items(schedules, key = { it.id }) { schedule ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${formatTime(schedule.startTime)} \u2013 ${formatTime(schedule.endTime)}",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            schedule.daysOfWeek.sorted().joinToString(", ") { dayLabels[it] ?: "" },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = schedule.enabled,
                        onCheckedChange = { checked ->
                            viewModel.saveSchedule(schedule.copy(enabled = checked))
                        }
                    )
                    IconButton(onClick = { viewModel.removeSchedule(schedule) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove")
                    }
                }
                HorizontalDivider()
            }
        }
    }

    if (showDialog) {
        NewScheduleDialog(
            onDismiss = { showDialog = false },
            onSave = { schedule ->
                viewModel.saveSchedule(schedule)
                showDialog = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewScheduleDialog(onDismiss: () -> Unit, onSave: (BlockSchedule) -> Unit) {
    var selectedDays by remember { mutableStateOf(setOf(1, 2, 3, 4, 5)) } // default: weekdays

    val startState = rememberTimePickerState(initialHour = 9, initialMinute = 0, is24Hour = false)
    val endState = rememberTimePickerState(initialHour = 17, initialMinute = 0, is24Hour = false)
    var editingStart by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Schedule") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text("Days", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(4.dp))
                FlowRowDays(selectedDays) { day, isSelected ->
                    selectedDays = if (isSelected) selectedDays + day else selectedDays - day
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = editingStart,
                        onClick = { editingStart = true },
                        label = { Text("Start: ${formatTime(startState.hour, startState.minute)}") }
                    )
                    FilterChip(
                        selected = !editingStart,
                        onClick = { editingStart = false },
                        label = { Text("End: ${formatTime(endState.hour, endState.minute)}") }
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))

                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (editingStart) {
                        TimePicker(state = startState)
                    } else {
                        TimePicker(state = endState)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val schedule = BlockSchedule(
                    startTime = "%02d:%02d".format(startState.hour, startState.minute),
                    endTime = "%02d:%02d".format(endState.hour, endState.minute),
                    daysOfWeek = selectedDays,
                    enabled = true
                )
                onSave(schedule)
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowDays(selectedDays: Set<Int>, onToggle: (Int, Boolean) -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        dayLabels.forEach { (day, label) ->
            val isSelected = day in selectedDays
            FilterChip(
                selected = isSelected,
                onClick = { onToggle(day, !isSelected) },
                label = { Text(label) }
            )
        }
    }
}
