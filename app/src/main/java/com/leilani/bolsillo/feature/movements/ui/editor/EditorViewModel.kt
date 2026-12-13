package com.leilani.bolsillo.feature.movements.ui.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.leilani.bolsillo.core.datastore.UserPreferences
import com.leilani.bolsillo.core.money.AmountInput
import com.leilani.bolsillo.core.time.AppClock
import com.leilani.bolsillo.feature.categories.domain.Category
import com.leilani.bolsillo.feature.categories.domain.CategoryGroup
import com.leilani.bolsillo.feature.categories.domain.CategoryRepository
import com.leilani.bolsillo.feature.movements.domain.DeletedMovementBus
import com.leilani.bolsillo.feature.movements.domain.Movement
import com.leilani.bolsillo.feature.movements.domain.MovementRepository
import com.leilani.bolsillo.feature.movements.domain.MovementType
import com.leilani.bolsillo.feature.movements.domain.PaymentMethod
import com.leilani.bolsillo.feature.movements.domain.Profile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

data class EditorUiState(
    val id: Long = 0,
    val type: MovementType = MovementType.EXPENSE,
    val amount: AmountInput = AmountInput(),
    val category: Category? = null,
    val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    val profile: Profile = Profile.PERSONAL,
    val date: LocalDate,
    val time: LocalTime,
    val note: String = "",
    val frequent: List<Category> = emptyList(),
    val loaded: Boolean = false,
    val finished: Boolean = false,
    val original: Movement? = null,
) {
    val isEdit: Boolean get() = id != 0L
    /** Los movimientos que genera Cuentas (intereses, pérdidas) solo se cambian desde Cuentas. */
    val isAutomatic: Boolean get() = original != null && original.source != com.leilani.bolsillo.feature.movements.domain.MovementSource.MANUAL
    val canSave: Boolean get() = amount.cents > 0 && category != null && !isAutomatic
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class EditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val movements: MovementRepository,
    private val categories: CategoryRepository,
    private val prefs: UserPreferences,
    private val deletedBus: DeletedMovementBus,
    private val clock: AppClock,
) : ViewModel() {

    private val movementId: Long = savedStateHandle.get<Long>(ARG_ID) ?: 0L

    private val _state = MutableStateFlow(EditorUiState(date = clock.today(), time = clock.now().toLocalTime().withSecond(0).withNano(0)))
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    /** Categorías del tipo seleccionado, sin las automáticas. */
    val groups: StateFlow<List<CategoryGroup>> = _state.map { it.type }.distinctUntilChanged()
        .flatMapLatest { type -> categories.observeGroups(type) }
        .map { list ->
            list.map { g -> g.copy(subcategories = g.subcategories.filter { !it.isSystem }) }
                .filter { it.subcategories.isNotEmpty() }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            if (movementId != 0L) {
                val m = movements.get(movementId)
                if (m != null) {
                    _state.update {
                        it.copy(
                            id = m.id, type = m.type, amount = AmountInput.fromCents(m.amountCents),
                            category = categories.get(m.categoryId), paymentMethod = m.paymentMethod,
                            profile = m.profile, date = m.date, time = m.time, note = m.note.orEmpty(),
                            original = m,
                        )
                    }
                }
            } else {
                val p = prefs.prefs.first()
                _state.update { it.copy(paymentMethod = p.lastPaymentMethod, profile = p.profileFilter.profile ?: p.lastProfile) }
            }
            loadFrequent()
            _state.update { it.copy(loaded = true) }
        }
    }

    private suspend fun loadFrequent() {
        val type = _state.value.type
        val frequent = categories.mostUsedSubcategories(type, FREQUENT_COUNT)
        _state.update { if (it.type == type) it.copy(frequent = frequent) else it }
    }

    fun setType(type: MovementType) {
        if (_state.value.type == type) return
        _state.update { it.copy(type = type, category = null, frequent = emptyList()) }
        viewModelScope.launch { loadFrequent() }
    }

    fun press(key: Char) = _state.update { it.copy(amount = it.amount.press(key)) }
    fun backspace() = _state.update { it.copy(amount = it.amount.backspace()) }
    fun selectCategory(c: Category) = _state.update { it.copy(category = c) }
    fun setPayment(p: PaymentMethod) = _state.update { it.copy(paymentMethod = p) }
    fun setProfile(p: Profile) = _state.update { it.copy(profile = p) }
    fun setDate(d: LocalDate) = _state.update { it.copy(date = d) }
    fun setNote(n: String) = _state.update { it.copy(note = n.take(140)) }

    fun save() {
        val s = _state.value
        val category = s.category ?: return
        if (!s.canSave) return
        viewModelScope.launch {
            val base = s.original
            val movement = Movement(
                id = s.id,
                type = s.type,
                amountCents = s.amount.cents,
                categoryId = category.id,
                paymentMethod = s.paymentMethod,
                profile = s.profile,
                date = s.date,
                time = s.time,
                note = s.note.trim().ifEmpty { null },
                source = base?.source ?: com.leilani.bolsillo.feature.movements.domain.MovementSource.MANUAL,
                sourceRefId = base?.sourceRefId,
                createdAt = base?.createdAt ?: 0,
                updatedAt = base?.updatedAt ?: 0,
            )
            movements.save(movement)
            prefs.rememberLastUsed(s.paymentMethod, s.profile)
            _state.update { it.copy(finished = true) }
        }
    }

    fun delete() {
        val id = _state.value.id
        if (id == 0L || _state.value.isAutomatic) return
        viewModelScope.launch {
            movements.delete(id)?.let(deletedBus::publish)
            _state.update { it.copy(finished = true) }
        }
    }

    companion object {
        const val ARG_ID = "id"
        const val FREQUENT_COUNT = 8
    }
}
