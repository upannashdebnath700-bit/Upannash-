package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class AgencyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("ব্যবহারকারীকে আগে Google দিয়ে সাইন ইন করতে হবে।")

    private fun <T> Flow<T>.logFirestoreErrors(
        uid: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val safeName = (user.displayName?.trim().takeUnless { it.isNullOrEmpty() }
                    ?: user.email?.substringBefore("@")
                    ?: "User").take(80)
                val safeEmail = (user.email ?: "user@example.com").take(120)
                val payload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "name" to safeName,
                    "email" to safeEmail,
                    "phone" to "",
                    "photoUrl" to user.photoUrl?.toString()?.take(500),
                    "balance" to 0.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun checkIsAdminDocument(uid: String): Boolean = try {
        val doc = db.collection("admins").document(uid).get().await()
        doc.exists()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    suspend fun seedDefaultsIfEmpty(): Result<Unit> {
        return try {
            requireUserId()
            val catSnapshot = db.collection("categories").limit(1).get().await()
            val paySnapshot = db.collection("settings").document("payment").get().await()
            if (!catSnapshot.isEmpty && paySnapshot.exists()) {
                return Result.success(Unit)
            }
            val batch = db.batch()
            if (catSnapshot.isEmpty) {
                AgencyDefaults.categories.forEach { cat ->
                    batch.set(
                        db.collection("categories").document(cat.id),
                        mapOf(
                            "name" to cat.name,
                            "iconKey" to cat.iconKey,
                            "sortOrder" to cat.sortOrder,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                AgencyDefaults.services.forEach { srv ->
                    batch.set(
                        db.collection("services").document(srv.id),
                        mapOf(
                            "categoryId" to srv.categoryId,
                            "name" to srv.name,
                            "description" to srv.description,
                            "price" to srv.price,
                            "active" to true,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            if (!paySnapshot.exists()) {
                batch.set(
                    db.collection("settings").document("payment"),
                    mapOf(
                        "method" to AgencyDefaults.DEFAULT_PAYMENT_METHOD,
                        "number" to AgencyDefaults.DEFAULT_PAYMENT_NUMBER,
                        "instructions" to AgencyDefaults.DEFAULT_PAYMENT_INSTRUCTIONS,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "categories/services/settings")
            Result.failure(e)
        }
    }

    // --- Real-time Streams ---

    fun observeUserProfile(uid: String): Flow<UserProfile?> =
        db.collection("users").document(uid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .logFirestoreErrors(uid, OperationType.GET, "users/$uid")

    fun observeCategories(uid: String): Flow<List<ServiceCategory>> =
        db.collection("categories")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(ServiceCategory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.sortOrder }
            }
            .logFirestoreErrors(uid, OperationType.LIST, "categories")

    fun observeServices(uid: String): Flow<List<ServiceItem>> =
        db.collection("services")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(ServiceItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.name.lowercase() }
            }
            .logFirestoreErrors(uid, OperationType.LIST, "services")

    fun observeUserOrders(uid: String): Flow<List<ServiceOrder>> =
        db.collection("orders")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(ServiceOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .logFirestoreErrors(uid, OperationType.LIST, "orders")

    fun observeUserRecharges(uid: String): Flow<List<RechargeRequest>> =
        db.collection("recharges")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(RechargeRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .logFirestoreErrors(uid, OperationType.LIST, "recharges")

    fun observePaymentSettings(uid: String): Flow<PaymentSettings?> =
        db.collection("settings").document("payment")
            .snapshots()
            .map { snapshot ->
                snapshot.toObject(PaymentSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .logFirestoreErrors(uid, OperationType.GET, "settings/payment")

    // --- Admin Streams ---

    fun observeAllUsers(adminUid: String): Flow<List<UserProfile>> =
        db.collection("users")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .logFirestoreErrors(adminUid, OperationType.LIST, "users")

    fun observeAllOrders(adminUid: String): Flow<List<ServiceOrder>> =
        db.collection("orders")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(ServiceOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .logFirestoreErrors(adminUid, OperationType.LIST, "orders")

    fun observeAllRecharges(adminUid: String): Flow<List<RechargeRequest>> =
        db.collection("recharges")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(RechargeRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .logFirestoreErrors(adminUid, OperationType.LIST, "recharges")

    // --- Customer Mutations ---

    suspend fun updateProfile(uid: String, name: String, phone: String): Result<Unit> {
        val path = "users/$uid"
        return try {
            val authUid = requireUserId()
            check(authUid == uid) { "অন্য ব্যবহারকারীর প্রোফাইল আপডেট করা যাবে না।" }
            val trimmedName = name.trim()
            val trimmedPhone = phone.trim()
            require(trimmedName.length in 1..80) { "সঠিক নাম লিখুন (১–৮০ অক্ষর)।" }
            require(trimmedPhone.length <= 20) { "মোবাইল নম্বর ২০ অক্ষরের কম হতে হবে।" }
            db.collection("users").document(uid).update(
                mapOf(
                    "name" to trimmedName,
                    "phone" to trimmedPhone,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun placeOrderAtomic(
        profile: UserProfile,
        service: ServiceItem,
        info: String
    ): Result<String> {
        val orderId = "OA${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}"
        val path = "orders/$orderId"
        return try {
            val uid = requireUserId()
            check(profile.userId == uid) { "অ্যাকাউন্ট পরিবর্তন হয়েছে, আবার চেষ্টা করুন।" }
            val trimmedInfo = info.trim()
            require(trimmedInfo.length in 1..1500) { "অর্ডারের জন্য প্রয়োজনীয় তথ্য লিখুন।" }
            require(service.id.isNotBlank()) { "সার্ভিস নির্বাচন সঠিক নয়।" }

            val userRef = db.collection("users").document(uid)
            val serviceRef = db.collection("services").document(service.id)
            val orderRef = db.collection("orders").document(orderId)

            db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                val serviceSnap = tx.get(serviceRef)
                if (!userSnap.exists()) {
                    throw IllegalStateException("ব্যবহারকারীর প্রোফাইল পাওয়া যায়নি।")
                }
                if (!serviceSnap.exists()) {
                    throw IllegalStateException("সার্ভিসটি বর্তমানে উপলব্ধ নেই।")
                }
                val active = serviceSnap.getBoolean("active") ?: false
                if (!active) {
                    throw IllegalStateException("এই সার্ভিসটি সাময়িকভাবে বন্ধ আছে।")
                }
                val currentBalance = userSnap.getDouble("balance") ?: 0.0
                val catalogPrice = serviceSnap.getDouble("price")
                    ?: (serviceSnap.getLong("price")?.toDouble() ?: 0.0)
                val catalogName = serviceSnap.getString("name") ?: service.name
                val catalogCategoryId = serviceSnap.getString("categoryId") ?: service.categoryId

                if (catalogPrice <= 0.0) {
                    throw IllegalStateException("সার্ভিসের মূল্য সঠিক নয়।")
                }
                if (currentBalance + 0.0001 < catalogPrice) {
                    throw IllegalStateException("ওয়ালেট ব্যালেন্স পর্যাপ্ত নয়। রিচার্জ করুন।")
                }
                val newBalance = roundMoney((currentBalance - catalogPrice).coerceAtLeast(0.0))

                val orderPayload = mapOf(
                    "userId" to uid,
                    "userEmail" to profile.email.take(120),
                    "userName" to profile.name.ifBlank { "Customer" }.take(80),
                    "serviceId" to service.id,
                    "serviceName" to catalogName.take(100),
                    "categoryId" to catalogCategoryId,
                    "price" to catalogPrice,
                    "info" to trimmedInfo,
                    "status" to OrderStatus.Pending.label,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                tx.set(orderRef, orderPayload)
                tx.update(
                    userRef,
                    mapOf(
                        "balance" to newBalance,
                        "lastOrderId" to orderId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(orderId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitRechargeRequest(
        profile: UserProfile,
        amount: Double,
        transactionId: String
    ): Result<Unit> {
        val rechargeId = "RCH${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}"
        val path = "recharges/$rechargeId"
        return try {
            val uid = requireUserId()
            check(profile.userId == uid) { "অ্যাকাউন্ট পরিবর্তন হয়েছে।" }
            val trimmedTxn = transactionId.trim()
            require(amount in 10.0..100000.0) { "সঠিক পরিমাণ দিন (ন্যূনতম ₹10)।" }
            require(trimmedTxn.length in 3..80) { "সঠিক Transaction ID দিন (ন্যূনতম ৩ অক্ষর)।" }

            db.collection("recharges").document(rechargeId).set(
                mapOf(
                    "userId" to uid,
                    "userEmail" to profile.email.take(120),
                    "userName" to profile.name.ifBlank { "Customer" }.take(80),
                    "amount" to roundMoney(amount),
                    "transactionId" to trimmedTxn,
                    "status" to RechargeStatus.Pending.label,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Admin Mutations ---

    suspend fun adminUpdateOrderStatus(
        orderId: String,
        newStatus: OrderStatus,
        adminNote: String
    ): Result<Unit> {
        val path = "orders/$orderId"
        return try {
            requireUserId()
            require(orderId.isNotBlank()) { "Order ID খালি হতে পারবে না।" }
            val trimmedNote = adminNote.trim().take(500)
            db.collection("orders").document(orderId).update(
                mapOf(
                    "status" to newStatus.label,
                    "adminNote" to trimmedNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminProcessRecharge(
        recharge: RechargeRequest,
        approve: Boolean,
        adminNote: String
    ): Result<Unit> {
        val path = "recharges/${recharge.id}"
        return try {
            requireUserId()
            require(recharge.id.isNotBlank()) { "Recharge ID খালি।" }
            val rechargeRef = db.collection("recharges").document(recharge.id)
            val userRef = db.collection("users").document(recharge.userId)
            val trimmedNote = adminNote.trim().take(500)
            val targetStatus = if (approve) RechargeStatus.Approved.label else RechargeStatus.Rejected.label

            db.runTransaction { tx ->
                val rechargeSnap = tx.get(rechargeRef)
                if (!rechargeSnap.exists()) {
                    throw IllegalStateException("রিচার্জ রিকোয়েস্ট পাওয়া যায়নি।")
                }
                val currentStatus = rechargeSnap.getString("status") ?: ""
                if (currentStatus != RechargeStatus.Pending.label) {
                    throw IllegalStateException("এই রিকোয়েস্টটি আগেই প্রসেস করা হয়েছে।")
                }
                val amount = rechargeSnap.getDouble("amount")
                    ?: (rechargeSnap.getLong("amount")?.toDouble() ?: 0.0)
                if (approve) {
                    val userSnap = tx.get(userRef)
                    if (!userSnap.exists()) {
                        throw IllegalStateException("ইউজারের অ্যাকাউন্ট পাওয়া যায়নি।")
                    }
                    val currentBalance = userSnap.getDouble("balance")
                        ?: (userSnap.getLong("balance")?.toDouble() ?: 0.0)
                    tx.update(
                        userRef,
                        mapOf(
                            "balance" to roundMoney(currentBalance + amount),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                tx.update(
                    rechargeRef,
                    mapOf(
                        "status" to targetStatus,
                        "adminNote" to trimmedNote,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminAdjustUserBalance(targetUid: String, newBalance: Double): Result<Unit> {
        val path = "users/$targetUid"
        return try {
            requireUserId()
            require(targetUid.isNotBlank()) { "User ID খালি।" }
            require(newBalance in 0.0..10000000.0) { "ব্যালেন্স ০ বা তার বেশি হতে হবে।" }
            db.collection("users").document(targetUid).update(
                mapOf(
                    "balance" to roundMoney(newBalance),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminSaveCategory(
        id: String?,
        name: String,
        iconKey: String,
        sortOrder: Long
    ): Result<Unit> {
        val docId = id?.takeIf { it.isNotBlank() }
            ?: "cat_${UUID.randomUUID().toString().replace("-", "").take(10)}"
        val path = "categories/$docId"
        return try {
            requireUserId()
            val trimmedName = name.trim()
            require(trimmedName.length in 1..60) { "ক্যাটাগরির নাম লিখুন।" }
            val ref = db.collection("categories").document(docId)
            if (id.isNullOrBlank()) {
                ref.set(
                    mapOf(
                        "name" to trimmedName,
                        "iconKey" to iconKey.ifBlank { "build" }.take(30),
                        "sortOrder" to sortOrder.coerceIn(0L, 1000L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "name" to trimmedName,
                        "iconKey" to iconKey.ifBlank { "build" }.take(30),
                        "sortOrder" to sortOrder.coerceIn(0L, 1000L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun adminDeleteCategory(id: String): Result<Unit> {
        val path = "categories/$id"
        return try {
            requireUserId()
            db.collection("categories").document(id).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun adminSaveService(
        id: String?,
        categoryId: String,
        name: String,
        description: String,
        price: Double,
        active: Boolean
    ): Result<Unit> {
        val docId = id?.takeIf { it.isNotBlank() }
            ?: "srv_${UUID.randomUUID().toString().replace("-", "").take(10)}"
        val path = "services/$docId"
        return try {
            requireUserId()
            val trimmedName = name.trim()
            val trimmedDesc = description.trim().take(300)
            require(categoryId.isNotBlank()) { "ক্যাটাগরি নির্বাচন করুন।" }
            require(trimmedName.length in 1..100) { "সার্ভিসের নাম লিখুন।" }
            require(price in 1.0..100000.0) { "সঠিক মূল্য দিন (₹1 – ₹1,00,000)।" }
            val ref = db.collection("services").document(docId)
            if (id.isNullOrBlank()) {
                ref.set(
                    mapOf(
                        "categoryId" to categoryId,
                        "name" to trimmedName,
                        "description" to trimmedDesc,
                        "price" to roundMoney(price),
                        "active" to active,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "categoryId" to categoryId,
                        "name" to trimmedName,
                        "description" to trimmedDesc,
                        "price" to roundMoney(price),
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun adminDeleteService(id: String): Result<Unit> {
        val path = "services/$id"
        return try {
            requireUserId()
            db.collection("services").document(id).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun adminSavePaymentSettings(
        method: String,
        number: String,
        instructions: String
    ): Result<Unit> {
        val path = "settings/payment"
        return try {
            requireUserId()
            val trimmedMethod = method.trim()
            val trimmedNumber = number.trim()
            val trimmedInstructions = instructions.trim().take(500)
            require(trimmedMethod.length in 1..50) { "পেমেন্ট মেথড লিখুন।" }
            require(trimmedNumber.length in 1..100) { "পেমেন্ট নম্বর বা UPI ID লিখুন।" }
            db.collection("settings").document("payment").set(
                mapOf(
                    "method" to trimmedMethod,
                    "number" to trimmedNumber,
                    "instructions" to trimmedInstructions,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
