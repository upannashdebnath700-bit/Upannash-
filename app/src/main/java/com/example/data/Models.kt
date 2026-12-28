package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Locale

const val BOOTSTRAPPED_ADMIN_EMAIL = "upannashdebnath700@gmail.com"

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val email: String = "",
    val phone: String = "",
    val photoUrl: String? = null,
    val balance: Double = 0.0,
    val lastOrderId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ServiceCategory(
    @DocumentId val id: String = "",
    val name: String = "",
    val iconKey: String = "build",
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ServiceItem(
    @DocumentId val id: String = "",
    val categoryId: String = "",
    val name: String = "",
    val description: String = "",
    val price: Double = 0.0,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class OrderStatus(val label: String, val labelBn: String) {
    Pending("Pending", "পেন্ডিং"),
    Processing("Processing", "চলমান"),
    Completed("Completed", "সম্পন্ন"),
    Rejected("Rejected", "বাতিল");

    companion object {
        fun fromRaw(raw: String): OrderStatus =
            entries.firstOrNull { it.label.equals(raw, ignoreCase = true) } ?: Pending
    }
}

@Keep
@IgnoreExtraProperties
data class ServiceOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val userName: String = "",
    val serviceId: String = "",
    val serviceName: String = "",
    val categoryId: String = "",
    val price: Double = 0.0,
    val info: String = "",
    val status: String = OrderStatus.Pending.label,
    val adminNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: OrderStatus
        get() = OrderStatus.fromRaw(status)
}

enum class RechargeStatus(val label: String, val labelBn: String) {
    Pending("Pending", "যাচাই চলছে"),
    Approved("Approved", "অনুমোদিত"),
    Rejected("Rejected", "বাতিল");

    companion object {
        fun fromRaw(raw: String): RechargeStatus =
            entries.firstOrNull { it.label.equals(raw, ignoreCase = true) } ?: Pending
    }
}

@Keep
@IgnoreExtraProperties
data class RechargeRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val userName: String = "",
    val amount: Double = 0.0,
    val transactionId: String = "",
    val status: String = RechargeStatus.Pending.label,
    val adminNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: RechargeStatus
        get() = RechargeStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class PaymentSettings(
    @DocumentId val id: String = "",
    val method: String = "UPI",
    val number: String = "onlineagency@upi",
    val instructions: String = "পেমেন্ট করে Transaction ID জমা দিন। অ্যাডমিন যাচাই করে ব্যালেন্স যোগ করবেন।",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object AgencyDefaults {
    data class SeedCategory(val id: String, val name: String, val iconKey: String, val sortOrder: Long)
    data class SeedService(val id: String, val categoryId: String, val name: String, val description: String, val price: Double)

    val categories = listOf(
        SeedCategory("cat_nid", "NID Services", "badge", 1L),
        SeedCategory("cat_online", "Online Services", "computer", 2L),
        SeedCategory("cat_doc", "Document Services", "description", 3L),
        SeedCategory("cat_other", "Other Services", "build", 4L)
    )

    val services = listOf(
        SeedService("srv_nid_18", "cat_nid", "NID PDF 18 Digit", "১৭/১৮ ডিজিটের অফিসিয়াল PDF কপি", 50.0),
        SeedService("srv_nid_13", "cat_nid", "NID PDF 13 Digit", "১৩ ডিজিটের পুরোনো NID PDF কপি", 50.0),
        SeedService("srv_nid_server", "cat_nid", "NID Server Copy", "সম্পূর্ণ ভেরিফায়েড সার্ভার কপি", 80.0),
        SeedService("srv_nid_sig", "cat_nid", "NID Signature Copy", "স্বাক্ষরসহ দ্রুত কপি", 30.0),
        SeedService("srv_online_form", "cat_online", "Online Form Fill Up", "যেকোনো অনলাইন ফর্ম ও আবেদন পূরণ", 50.0),
        SeedService("srv_doc_pdf", "cat_doc", "Document PDF", "ডকুমেন্ট ফরম্যাটিং ও PDF কনভার্সন", 20.0)
    )

    const val DEFAULT_PAYMENT_METHOD = "UPI"
    const val DEFAULT_PAYMENT_NUMBER = "onlineagency@upi"
    const val DEFAULT_PAYMENT_INSTRUCTIONS = "পেমেন্ট করে Transaction ID জমা দিন। অ্যাডমিন যাচাই করে ব্যালেন্স যোগ করবেন।"
}

fun formatInr(amount: Double): String = String.format(Locale.US, "%.2f", amount)

fun roundMoney(amount: Double): Double = kotlin.math.round(amount * 100.0) / 100.0
