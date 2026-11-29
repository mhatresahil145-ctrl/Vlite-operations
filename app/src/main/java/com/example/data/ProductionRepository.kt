package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ProductionRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    private fun reportsCollection(userId: String) =
        db.collection("users").document(userId).collection("production_reports")

    fun observeReports(userId: String): Flow<List<ProductionReport>> = flow {
        require(userId.isNotBlank()) { "Authenticated userId is required." }
        val path = "users/$userId/production_reports"
        emitAll(
            reportsCollection(userId)
                .orderBy("reportDate", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ProductionReport::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<ProductionReport> { it.reportDate }
                            .thenByDescending { it.createdAt?.seconds ?: 0L }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createReport(draft: ProductionReportDraft): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/production_reports"
        return try {
            val validationError = ProductionValidation.validate(draft)
            if (validationError != null) {
                return Result.failure(IllegalArgumentException(validationError))
            }
            val uid = requireUserId()
            val docRef = reportsCollection(uid).document()
            docPath = docRef.path

            val payload = buildMap<String, Any> {
                put("userId", uid)
                put("reportDate", draft.reportDate.trim())
                put("shift", draft.shift.name)
                put("lineOrMachine", draft.lineOrMachine.trim())
                put("productName", draft.productName.trim())
                val batch = draft.batchNumber.trim()
                if (batch.isNotEmpty()) put("batchNumber", batch)
                put("operatorName", draft.operatorName.trim())
                put("targetQty", draft.targetQty)
                put("producedQty", draft.producedQty)
                put("rejectedQty", draft.rejectedQty)
                put("unit", draft.unit.trim())
                put("runtimeMinutes", draft.runtimeMinutes)
                put("downtimeMinutes", draft.downtimeMinutes)
                val reason = draft.downtimeReason.trim()
                if (reason.isNotEmpty() && reason != "None") put("downtimeReason", reason)
                val notes = draft.remarks.trim()
                if (notes.isNotEmpty()) put("remarks", notes)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateReport(reportId: String, draft: ProductionReportDraft): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/production_reports/$reportId"
        return try {
            val validationError = ProductionValidation.validate(draft)
            if (validationError != null) {
                return Result.failure(IllegalArgumentException(validationError))
            }
            val uid = requireUserId()
            require(reportId.isNotBlank()) { "Report ID must not be blank for update." }
            val docRef = reportsCollection(uid).document(reportId)
            docPath = docRef.path

            val updates = mapOf<String, Any>(
                "reportDate" to draft.reportDate.trim(),
                "shift" to draft.shift.name,
                "lineOrMachine" to draft.lineOrMachine.trim(),
                "productName" to draft.productName.trim(),
                "batchNumber" to draft.batchNumber.trim(),
                "operatorName" to draft.operatorName.trim(),
                "targetQty" to draft.targetQty,
                "producedQty" to draft.producedQty,
                "rejectedQty" to draft.rejectedQty,
                "unit" to draft.unit.trim(),
                "runtimeMinutes" to draft.runtimeMinutes,
                "downtimeMinutes" to draft.downtimeMinutes,
                "downtimeReason" to draft.downtimeReason.trim().let { if (it == "None") "" else it },
                "remarks" to draft.remarks.trim(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteReport(reportId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/production_reports/$reportId"
        return try {
            val uid = requireUserId()
            require(reportId.isNotBlank()) { "Report ID must not be blank for deletion." }
            val docRef = reportsCollection(uid).document(reportId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
