package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.WorkOrderRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun suggestNextWorkOrderNumber(existingCount: Int): String {
    val datePart = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
    val seq = (existingCount + 1).toString().padStart(2, '0')
    return "WO-$datePart-$seq"
}

@Composable
fun WorkOrderFormDialog(
    initialOrder: WorkOrderRecord?,
    existingCount: Int,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (orderNumber: String, customerName: String, inspectorName: String, notes: String) -> Unit
) {
    val isEdit = initialOrder != null
    var orderNumber by remember(initialOrder?.id) {
        mutableStateOf(initialOrder?.orderNumber.orEmpty())
    }
    var customerName by remember(initialOrder?.id) {
        mutableStateOf(initialOrder?.customerName.orEmpty())
    }
    var inspectorName by remember(initialOrder?.id) {
        mutableStateOf(initialOrder?.inspectorName.orEmpty())
    }
    var notes by remember(initialOrder?.id) {
        mutableStateOf(initialOrder?.notes.orEmpty())
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Text(
                text = if (isEdit) "编辑工单信息" else "新建作业工单",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isEdit) {
                        "修改当前工单编号或客户/质检员信息，关联设备记录保持不变。"
                    } else {
                        "请先输入本次质检作业的工单号，后续登记的多台设备及导出报表将按该工单归档。"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = orderNumber,
                    onValueChange = { orderNumber = it },
                    label = { Text("工单号*") },
                    placeholder = { Text("如 ${suggestNextWorkOrderNumber(existingCount)}") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_work_order_number")
                )

                if (!isEdit && orderNumber.isBlank()) {
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        TextButton(
                            onClick = { orderNumber = suggestNextWorkOrderNumber(existingCount) }
                        ) {
                            Text("一键填入建议单号：${suggestNextWorkOrderNumber(existingCount)}")
                        }
                    }
                }

                OutlinedTextField(
                    value = customerName,
                    onValueChange = { customerName = it },
                    label = { Text("客户 / 项目名称 (选填)") },
                    placeholder = { Text("如 某钢厂二期项目") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = inspectorName,
                    onValueChange = { inspectorName = it },
                    label = { Text("质检员 (选填)") },
                    placeholder = { Text("如 张工") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("工单备注 (选填)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(orderNumber, customerName, inspectorName, notes) },
                enabled = !isSaving && orderNumber.isNotBlank(),
                modifier = Modifier.testTag("confirm_work_order_button")
            ) {
                Text(
                    when {
                        isSaving -> "保存中..."
                        isEdit -> "保存修改"
                        else -> "创建工单"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text("取消")
            }
        }
    )
}
