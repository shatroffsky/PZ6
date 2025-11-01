package com.example.energycalculator.ui.task1

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.DecimalFormat
import kotlin.math.pow
import kotlin.math.sqrt

// --- Модель даних для ЕП ---
data class EReceiver(
    val id: Int,
    val name: String,
    val n: String,      // Кількість, шт
    val pN: String,     // Номінальна потужність, кВт
    val kB: String,     // Коефіцієнт використання
    val tgPhi: String,  // tg(φ)
    val cosPhi: String, // cos(φ)
    val nH: String,     // ККД (η)
    val uH: String      // Напруга, кВ
)

// --- Модель даних для проміжних сум ---
data class GroupLoads(
    val sum_nPh: Double = 0.0,    // Σ(n * Pн)
    val sum_nPhKb: Double = 0.0,  // Σ(n * Pн * kв)
    val sum_nPh2: Double = 0.0,   // Σ(n * Pн^2)
    val sum_nPhKbTg: Double = 0.0 // Σ(n * Pн * kв * tgφ)
)

// --- Стан UI ---
data class Task1UiState(
    val shrReceivers: List<EReceiver> = emptyList(),
    val largeReceivers: List<EReceiver> = emptyList(),
    val kpLevel2: String = "1.25", // Kp для T0=10 хв
    val kpLevel3: String = "0.7",  // Kp для T0=2.5 год
    val resultsShr: String = "Результати для ШР1...",
    val resultsTotal: String = "Результати для Цеху..."
)

// --- ViewModel ---
class Task1ViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(Task1UiState())
    val uiState: StateFlow<Task1UiState> = _uiState.asStateFlow()

    init {
        loadInitialData()
    }

    private fun loadInitialData() {
        // Дані з Таблиці 6.7, але з урахуванням Варіанту 2
        val variant2_P_Grinding = "21"
        val variant2_K_Polishing = "0.22"
        val variant2_tg_Saw = "1.56"

        val shrData = listOf(
            EReceiver(1, "Шліфув. (1-4)", "4", variant2_P_Grinding, "0.15", "1.33", "0.9", "0.92", "0.38"),
            EReceiver(2, "Свердлил. (5-6)", "2", "14", "0.12", "1.0", "0.9", "0.92", "0.38"),
            EReceiver(3, "Фугувал. (9-12)", "4", "42", "0.15", "1.33", "0.9", "0.92", "0.38"),
            EReceiver(4, "Циркуляр. (13)", "1", "36", "0.3", variant2_tg_Saw, "0.9", "0.92", "0.38"),
            EReceiver(5, "Прес (16)", "1", "20", "0.5", "0.75", "0.9", "0.92", "0.38"),
            EReceiver(6, "Полірувал. (24)", "1", "40", variant2_K_Polishing, "1.0", "0.9", "0.92", "0.38"),
            EReceiver(7, "Фрезер. (26-27)", "2", "32", "0.2", "1.0", "0.9", "0.92", "0.38"),
            EReceiver(8, "Вентилят. (36)", "1", "20", "0.65", "0.75", "0.9", "0.92", "0.38")
        )
        val largeData = listOf(
            EReceiver(9, "Зварюв. трансф.", "2", "100", "0.2", "3.0", "0.9", "0.92", "0.38"),
            EReceiver(10, "Сушильна шафа", "2", "120", "0.8", "0.0", "0.9", "0.92", "0.38") // tgPhi=0 (чисто активне)
        )
        _uiState.update {
            it.copy(shrReceivers = shrData, largeReceivers = largeData)
        }
    }

    // --- Функції оновлення полів ---
    fun updateField(id: Int, field: String, value: String) {
        viewModelScope.launch {
            _uiState.update { currentState ->
                val newShr = currentState.shrReceivers.map {
                    if (it.id == id) updateReceiver(it, field, value) else it
                }
                val newLarge = currentState.largeReceivers.map {
                    if (it.id == id) updateReceiver(it, field, value) else it
                }
                currentState.copy(shrReceivers = newShr, largeReceivers = newLarge)
            }
        }
    }

    private fun updateReceiver(receiver: EReceiver, field: String, value: String): EReceiver {
        return when (field) {
            "n" -> receiver.copy(n = value)
            "pN" -> receiver.copy(pN = value)
            "kB" -> receiver.copy(kB = value)
            "tgPhi" -> receiver.copy(tgPhi = value)
            "cosPhi" -> receiver.copy(cosPhi = value)
            "nH" -> receiver.copy(nH = value)
            "uH" -> receiver.copy(uH = value)
            else -> receiver
        }
    }

    fun updateKpLevel2(value: String) { _uiState.update { it.copy(kpLevel2 = value) } }
    fun updateKpLevel3(value: String) { _uiState.update { it.copy(kpLevel3 = value) } }


    // --- Логіка розрахунку ---
    fun calculate() {
        val shrLoads = calculateGroupLoads(_uiState.value.shrReceivers)
        val largeLoads = calculateGroupLoads(_uiState.value.largeReceivers)

        // Розрахунок Рівня 2 (ШР1)
        val resultsShr = performCalculation(
            groupLoads = shrLoads,
            kp = _uiState.value.kpLevel2.toDoubleOrNull() ?: 1.0,
            uH = _uiState.value.shrReceivers.first().uH.toDoubleOrNull() ?: 0.38,
            levelName = "ШР1 (Рівень 2)"
        )

        // Розрахунок Рівня 3 (Цех)
        val totalLoads = GroupLoads(
            sum_nPh = 3 * shrLoads.sum_nPh + largeLoads.sum_nPh,
            sum_nPhKb = 3 * shrLoads.sum_nPhKb + largeLoads.sum_nPhKb,
            sum_nPh2 = 3 * shrLoads.sum_nPh2 + largeLoads.sum_nPh2,
            sum_nPhKbTg = 3 * shrLoads.sum_nPhKbTg + largeLoads.sum_nPhKbTg
        )

        val resultsTotal = performCalculation(
            groupLoads = totalLoads,
            kp = _uiState.value.kpLevel3.toDoubleOrNull() ?: 1.0,
            uH = _uiState.value.shrReceivers.first().uH.toDoubleOrNull() ?: 0.38,
            levelName = "Всього по цеху (Рівень 3)"
        )

        _uiState.update { it.copy(resultsShr = resultsShr, resultsTotal = resultsTotal) }
    }

    // Допоміжна функція для розрахунку проміжних сум
    private fun calculateGroupLoads(receivers: List<EReceiver>): GroupLoads {
        var sum_nPh = 0.0
        var sum_nPhKb = 0.0
        var sum_nPh2 = 0.0
        var sum_nPhKbTg = 0.0

        receivers.forEach {
            val n = it.n.toDoubleOrNull() ?: 0.0
            val pN = it.pN.toDoubleOrNull() ?: 0.0
            val kB = it.kB.toDoubleOrNull() ?: 0.0
            val tgPhi = it.tgPhi.toDoubleOrNull() ?: 0.0

            sum_nPh += n * pN
            sum_nPhKb += n * pN * kB
            sum_nPh2 += n * pN.pow(2)
            sum_nPhKbTg += n * pN * kB * tgPhi
        }
        return GroupLoads(sum_nPh, sum_nPhKb, sum_nPh2, sum_nPhKbTg)
    }

    // Загальна логіка розрахунку для будь-якого рівня
    private fun performCalculation(groupLoads: GroupLoads, kp: Double, uH: Double, levelName: String): String {
        if (groupLoads.sum_nPh == 0.0 || groupLoads.sum_nPh2 == 0.0) return "Помилка: Сума Pн або Pн^2 = 0"

        // 4.1. Груповий коефіцієнт використання
        val kb_group = groupLoads.sum_nPhKb / groupLoads.sum_nPh
        // 4.2. Ефективна кількість ЕП
        val ne_group = groupLoads.sum_nPh.pow(2) / groupLoads.sum_nPh2
        // 4.3. Kp - беремо з UI
        // 4.4. Розрахункове активне навантаження
        val pP = kp * groupLoads.sum_nPhKb
        // 4.5. Розрахункове реактивне навантаження
        val qP = if (ne_group.toInt() <= 10) {
            1.1 * groupLoads.sum_nPhKbTg
        } else {
            1.0 * groupLoads.sum_nPhKbTg
        }
        // 4.6. Повна потужність
        val sP = sqrt(pP.pow(2) + qP.pow(2))
        // 4.7. Розрахунковий груповий струм (використовуємо формулу з прикладу 4.7 [cite: 786])
        val iP = if (uH == 0.0) 0.0 else pP / uH

        val df = DecimalFormat("#.##")
        return """
            Результати для "$levelName":
            Σ(n·Pн): ${df.format(groupLoads.sum_nPh)} кВт
            Σ(n·Pн·kв): ${df.format(groupLoads.sum_nPhKb)} кВт
            Σ(n·Pн^2): ${df.format(groupLoads.sum_nPh2)} кВт²
            Σ(n·Pн·kв·tgφ): ${df.format(groupLoads.sum_nPhKbTg)} квар
            ---
            Груповий Kв: ${df.format(kb_group)}
            Ефективна nₑ: ${df.format(ne_group)} (≈${ne_group.toInt()})
            ---
            Розрахунковий Kp: $kp (задано)
            Розрахункове Pр: ${df.format(pP)} кВт
            Розрахункове Qр: ${df.format(qP)} квар
            Повна Sр: ${df.format(sP)} кВ·А
            Розрахунковий Iр: ${df.format(iP)} А
        """.trimIndent()
    }
}

// --- UI Екран ---
@Composable
fun Task1Screen(modifier: Modifier = Modifier, viewModel: Task1ViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsState()
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .padding(16.dp)
            .verticalScroll(scrollState)
    ) {
        Text("Вхідні дані (Варіант 2)", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))

        // --- Блок 1: ЕП для ШР1 ---
        Text("Електроприймачі (ЕП) для ШР1", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        uiState.shrReceivers.forEach { receiver ->
            ReceiverInputGroup(receiver, viewModel::updateField)
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider()

        // --- Блок 2: Крупні ЕП ---
        Spacer(Modifier.height(8.dp))
        Text("Крупні ЕП (від ТП)", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        uiState.largeReceivers.forEach { receiver ->
            ReceiverInputGroup(receiver, viewModel::updateField)
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider()

        // --- Блок 3: Коефіцієнти Kp ---
        Spacer(Modifier.height(8.dp))
        Text("Розрахункові Коефіцієнти Kp", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text("(Знайти за Таблицями 6.3 та 6.4 згідно розрах. Kв та nₑ)", fontSize = 12.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            CalculatorInput(
                label = "Kp (Рівень 2, T0=10хв)",
                value = uiState.kpLevel2,
                onValueChange = viewModel::updateKpLevel2,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            CalculatorInput(
                label = "Kp (Рівень 3, T0=2.5г)",
                value = uiState.kpLevel3,
                onValueChange = viewModel::updateKpLevel3,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(16.dp))

        // --- Кнопка та Результати ---
        Button(onClick = { viewModel.calculate() }, modifier = Modifier.fillMaxWidth()) {
            Text("Розрахувати навантаження")
        }
        Spacer(Modifier.height(16.dp))
        HorizontalDivider()
        Spacer(Modifier.height(16.dp))

        Text("Результати Розрахунку", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(uiState.resultsShr, lineHeight = 20.sp)
        Spacer(Modifier.height(16.dp))
        HorizontalDivider()
        Spacer(Modifier.height(16.dp))
        Text(uiState.resultsTotal, lineHeight = 20.sp)
    }
}

// --- Компонент UI для групи полів вводу ---
@Composable
fun ReceiverInputGroup(
    receiver: EReceiver,
    onUpdate: (Int, String, String) -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Text(receiver.name, fontWeight = FontWeight.SemiBold)
        Row {
            CalculatorInput("n (шт)", receiver.n, { onUpdate(receiver.id, "n", it) }, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            CalculatorInput("Pн (кВт)", receiver.pN, { onUpdate(receiver.id, "pN", it) }, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            CalculatorInput("Kв", receiver.kB, { onUpdate(receiver.id, "kB", it) }, Modifier.weight(1f))
        }
        Row {
            CalculatorInput("tg(φ)", receiver.tgPhi, { onUpdate(receiver.id, "tgPhi", it) }, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            CalculatorInput("cos(φ)", receiver.cosPhi, { onUpdate(receiver.id, "cosPhi", it) }, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            CalculatorInput("η (ККД)", receiver.nH, { onUpdate(receiver.id, "nH", it) }, Modifier.weight(1f))
        }
    }
}

// --- Базовий компонент UI для поля вводу ---
@Composable
fun CalculatorInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 12.sp) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier.padding(vertical = 4.dp),
        singleLine = true,
    )
}