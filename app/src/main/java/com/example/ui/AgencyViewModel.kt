package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AgencyRepository
import com.example.data.BOOTSTRAPPED_ADMIN_EMAIL
import com.example.data.OrderStatus
import com.example.data.PaymentSettings
import com.example.data.RechargeRequest
import com.example.data.ServiceCategory
import com.example.data.ServiceItem
import com.example.data.ServiceOrder
import com.example.data.UiState
import com.example.data.UserProfile
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class AgencyViewModel(
    private val repository: AgencyRepository,
    private val currentUserId: String,
    private val currentUser: FirebaseUser
) : ViewModel() {

    private val _isAdmin = MutableStateFlow(
        currentUser.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) && currentUser.isEmailVerified
    )
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).toUiState("প্রোফাইল লোড করা যায়নি।")

    val categoriesState: StateFlow<UiState<List<ServiceCategory>>> =
        repository.observeCategories(currentUserId).toUiState("ক্যাটাগরি লোড করা যায়নি।")

    val servicesState: StateFlow<UiState<List<ServiceItem>>> =
        repository.observeServices(currentUserId).toUiState("সার্ভিস লোড করা যায়নি।")

    val userOrdersState: StateFlow<UiState<List<ServiceOrder>>> =
        repository.observeUserOrders(currentUserId).toUiState("অর্ডার হিস্টোরি লোড করা যায়নি।")

    val userRechargesState: StateFlow<UiState<List<RechargeRequest>>> =
        repository.observeUserRecharges(currentUserId).toUiState("রিচার্জ হিস্টোরি লোড করা যায়নি।")

    val paymentSettingsState: StateFlow<UiState<PaymentSettings?>> =
        repository.observePaymentSettings(currentUserId).toUiState("পেমেন্ট তথ্য লোড করা যায়নি।")

    val adminUsersState: StateFlow<UiState<List<UserProfile>>> =
        _isAdmin.flatMapLatest { admin ->
            if (admin) repository.observeAllUsers(currentUserId).toUiStateRaw()
            else flowOf(UiState.Success(emptyList()))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val adminOrdersState: StateFlow<UiState<List<ServiceOrder>>> =
        _isAdmin.flatMapLatest { admin ->
            if (admin) repository.observeAllOrders(currentUserId).toUiStateRaw()
            else flowOf(UiState.Success(emptyList()))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val adminRechargesState: StateFlow<UiState<List<RechargeRequest>>> =
        _isAdmin.flatMapLatest { admin ->
            if (admin) repository.observeAllRecharges(currentUserId).toUiStateRaw()
            else flowOf(UiState.Success(emptyList()))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUser).onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "প্রোফাইল তৈরি করতে সমস্যা হয়েছে।")
            }
            val adminDoc = repository.checkIsAdminDocument(currentUserId)
            val verifiedEmailAdmin =
                currentUser.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) &&
                    currentUser.isEmailVerified
            val resolvedAdmin = verifiedEmailAdmin || adminDoc
            _isAdmin.value = resolvedAdmin
            if (resolvedAdmin) {
                repository.seedDefaultsIfEmpty()
            }
        }
    }

    private fun <T> Flow<T>.toUiState(fallbackError: String): StateFlow<UiState<T>> =
        toUiStateRaw(fallbackError).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private fun <T> Flow<T>.toUiStateRaw(fallbackError: String = "ডেটা লোড করা যায়নি।"): Flow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Stream error", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: fallbackError))
            }

    fun emitMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    fun seedDefaultCatalog() = launchAction(
        successMessage = "ডিফল্ট ক্যাটাগরি ও সার্ভিস সফলভাবে সেটআপ হয়েছে।",
        block = { repository.seedDefaultsIfEmpty() }
    )

    fun updateProfile(name: String, phone: String, onDone: () -> Unit = {}) = launchAction(
        successMessage = "প্রোফাইল আপডেট হয়েছে।",
        onSuccess = { onDone() },
        block = { repository.updateProfile(currentUserId, name, phone) }
    )

    fun placeOrder(
        service: ServiceItem,
        info: String,
        onInsufficientBalance: () -> Unit,
        onSuccess: (String) -> Unit
    ) {
        val profile = (profileState.value as? UiState.Success)?.data
        if (profile == null) {
            emitMessage("প্রোফাইল লোড হচ্ছে, একটু পর আবার চেষ্টা করুন।")
            return
        }
        if (info.trim().isEmpty()) {
            emitMessage("প্রয়োজনীয় তথ্য লিখুন।")
            return
        }
        if (profile.balance + 0.0001 < service.price) {
            emitMessage("ওয়ালেট ব্যালেন্স পর্যাপ্ত নয়। রিচার্জ করুন।")
            onInsufficientBalance()
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val result = repository.placeOrderAtomic(profile, service, info)
                result.onSuccess { orderId ->
                    emitMessage("অর্ডার গ্রহণ করা হয়েছে ($orderId)")
                    onSuccess(orderId)
                }.onFailure { err ->
                    val msg = err.localizedMessage ?: "অর্ডার করা যায়নি।"
                    emitMessage(msg)
                    if (msg.contains("পর্যাপ্ত নয়")) onInsufficientBalance()
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun submitRecharge(amountText: String, transactionId: String, onSuccess: () -> Unit) {
        val profile = (profileState.value as? UiState.Success)?.data
        if (profile == null) {
            emitMessage("প্রোফাইল লোড হচ্ছে, একটু পর আবার চেষ্টা করুন।")
            return
        }
        val amount = amountText.trim().toDoubleOrNull()
        if (amount == null || amount < 10.0) {
            emitMessage("সঠিক পরিমাণ দিন (ন্যূনতম ₹10)।")
            return
        }
        if (transactionId.trim().length < 3) {
            emitMessage("সঠিক Transaction ID দিন।")
            return
        }
        launchAction(
            successMessage = "রিচার্জ রিকোয়েস্ট পাঠানো হয়েছে।",
            onSuccess = { onSuccess() },
            block = { repository.submitRechargeRequest(profile, amount, transactionId) }
        )
    }

    // --- Admin Actions ---

    fun adminUpdateOrderStatus(orderId: String, status: OrderStatus, note: String, onDone: () -> Unit = {}) =
        launchAction(
            successMessage = "অর্ডার স্ট্যাটাস আপডেট হয়েছে (${status.labelBn})।",
            onSuccess = { onDone() },
            block = { repository.adminUpdateOrderStatus(orderId, status, note) }
        )

    fun adminProcessRecharge(
        recharge: RechargeRequest,
        approve: Boolean,
        note: String,
        onDone: () -> Unit = {}
    ) = launchAction(
        successMessage = if (approve) "রিচার্জ অনুমোদন ও ব্যালেন্স যোগ হয়েছে।" else "রিচার্জ বাতিল করা হয়েছে।",
        onSuccess = { onDone() },
        block = { repository.adminProcessRecharge(recharge, approve, note) }
    )

    fun adminAdjustUserBalance(targetUid: String, newBalanceText: String, onDone: () -> Unit = {}) {
        val newBalance = newBalanceText.trim().toDoubleOrNull()
        if (newBalance == null || newBalance < 0.0) {
            emitMessage("সঠিক ব্যালেন্স লিখুন (০ বা তার বেশি)।")
            return
        }
        launchAction(
            successMessage = "ইউজারের ব্যালেন্স আপডেট হয়েছে।",
            onSuccess = { onDone() },
            block = { repository.adminAdjustUserBalance(targetUid, newBalance) }
        )
    }

    fun adminSaveCategory(
        id: String?,
        name: String,
        iconKey: String,
        sortOrderText: String,
        onDone: () -> Unit = {}
    ) {
        val sortOrder = sortOrderText.trim().toLongOrNull() ?: 1L
        launchAction(
            successMessage = if (id == null) "নতুন ক্যাটাগরি যোগ হয়েছে।" else "ক্যাটাগরি আপডেট হয়েছে।",
            onSuccess = { onDone() },
            block = { repository.adminSaveCategory(id, name, iconKey, sortOrder) }
        )
    }

    fun adminDeleteCategory(id: String) = launchAction(
        successMessage = "ক্যাটাগরি মুছে ফেলা হয়েছে।",
        block = { repository.adminDeleteCategory(id) }
    )

    fun adminSaveService(
        id: String?,
        categoryId: String,
        name: String,
        description: String,
        priceText: String,
        active: Boolean,
        onDone: () -> Unit = {}
    ) {
        val price = priceText.trim().toDoubleOrNull()
        if (price == null || price <= 0.0) {
            emitMessage("সঠিক মূল্য লিখুন।")
            return
        }
        launchAction(
            successMessage = if (id == null) "নতুন সার্ভিস যোগ হয়েছে।" else "সার্ভিস আপডেট হয়েছে।",
            onSuccess = { onDone() },
            block = { repository.adminSaveService(id, categoryId, name, description, price, active) }
        )
    }

    fun adminDeleteService(id: String) = launchAction(
        successMessage = "সার্ভিস মুছে ফেলা হয়েছে।",
        block = { repository.adminDeleteService(id) }
    )

    fun adminSavePaymentSettings(method: String, number: String, instructions: String) = launchAction(
        successMessage = "পেমেন্ট সেটিংস সেভ হয়েছে।",
        block = { repository.adminSavePaymentSettings(method, number, instructions) }
    )

    private fun <T> launchAction(
        successMessage: String,
        onSuccess: (T) -> Unit = {},
        block: suspend () -> Result<T>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                block()
                    .onSuccess { value ->
                        emitMessage(successMessage)
                        onSuccess(value)
                    }
                    .onFailure { err ->
                        emitMessage(err.localizedMessage ?: "কাজটি সম্পন্ন করা যায়নি।")
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    private companion object {
        const val TAG = "AgencyVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
