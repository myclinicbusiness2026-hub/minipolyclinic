package com.example.data

import android.content.Context
import com.example.model.*
import com.example.ui.screens.treatment.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object ClinicDataPersistence {
  private const val PREF_NAME = "shwe_khit_clinic_prefs"
  private const val KEY_PATIENTS = "patients"
  private const val KEY_MEDICINES = "medicines"
  private const val KEY_PROCEDURES = "procedures"
  private const val KEY_CONSULTATIONS = "consultations"
  private const val KEY_INVOICES = "invoices"
  private const val KEY_USERS = "users"
  private const val KEY_EXPENSES = "expenses"
  private const val KEY_VACCINES = "vaccines"
  private const val KEY_SUPPLIERS = "suppliers"
  private const val KEY_DELETED_PATIENT_IDS = "deleted_patient_ids"
  private const val KEY_DELETED_CONSULTATION_IDS = "deleted_consultation_ids"
  private const val KEY_DELETED_INVOICE_IDS = "deleted_invoice_ids"
  private const val KEY_DELETED_MEDICINE_IDS = "deleted_medicine_ids"
  private const val KEY_DELETED_USER_IDS = "deleted_user_ids"
  private const val KEY_DELETED_TREATMENT_CARD_IDS = "deleted_treatment_card_ids"
  private const val KEY_DELETED_LAB_ORDER_IDS = "deleted_lab_order_ids"
  private const val KEY_DELETED_LAB_INVOICE_IDS = "deleted_lab_invoice_ids"
  private const val KEY_DELETED_LAB_TEMPLATE_IDS = "deleted_lab_template_ids"
  private const val KEY_TREATMENT_CARDS = "treatment_cards"
  private const val KEY_CLINIC_SETTINGS = "clinic_settings"
  private const val KEY_DRAFT_CONSULTATIONS = "draft_consultations"
  private const val KEY_SELECTED_PATIENT_ID = "selected_patient_id"
  private const val KEY_MEDICINE_CATEGORIES = "medicine_categories_list"
  private const val KEY_MEDICINE_UNITS = "medicine_units_list"
  private const val KEY_LAB_ORDERS = "lab_orders_list"
  private const val KEY_LAB_TEMPLATES = "lab_templates_list"
  private const val KEY_LAB_INVOICES = "lab_invoices_list"
  private const val KEY_AUDIT_LOGS = "audit_logs_list"

  private fun getPrefs(context: Context) =
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

  // 1.5 Deleted Records Tracking (Tombstones for Local Wi-Fi Sync)
  fun saveDeletedPatientIds(context: Context, ids: Set<String>) {
    val arr = JSONArray()
    ids.forEach { arr.put(it) }
    getPrefs(context).edit().putString(KEY_DELETED_PATIENT_IDS, arr.toString()).apply()
  }

  fun loadDeletedPatientIds(context: Context): MutableSet<String> {
    val str = getPrefs(context).getString(KEY_DELETED_PATIENT_IDS, null) ?: return mutableSetOf()
    return try {
      val arr = JSONArray(str)
      val set = mutableSetOf<String>()
      for (i in 0 until arr.length()) {
        val id = arr.optString(i)
        if (id.isNotBlank()) set.add(id)
      }
      set
    } catch (_: Exception) {
      mutableSetOf()
    }
  }

  fun addDeletedPatientId(context: Context, id: String) {
    if (id.isBlank()) return
    val current = loadDeletedPatientIds(context)
    current.add(id)
    saveDeletedPatientIds(context, current)
  }

  fun removeDeletedPatientId(context: Context, id: String) {
    if (id.isBlank()) return
    val current = loadDeletedPatientIds(context)
    if (current.remove(id)) {
      saveDeletedPatientIds(context, current)
    }
  }

  fun saveDeletedConsultationIds(context: Context, ids: Set<String>) {
    val arr = JSONArray()
    ids.forEach { arr.put(it) }
    getPrefs(context).edit().putString(KEY_DELETED_CONSULTATION_IDS, arr.toString()).apply()
  }

  fun loadDeletedConsultationIds(context: Context): MutableSet<String> {
    val str = getPrefs(context).getString(KEY_DELETED_CONSULTATION_IDS, null) ?: return mutableSetOf()
    return try {
      val arr = JSONArray(str)
      val set = mutableSetOf<String>()
      for (i in 0 until arr.length()) {
        val id = arr.optString(i)
        if (id.isNotBlank()) set.add(id)
      }
      set
    } catch (_: Exception) {
      mutableSetOf()
    }
  }

  fun addDeletedConsultationId(context: Context, id: String) {
    if (id.isBlank()) return
    val current = loadDeletedConsultationIds(context)
    current.add(id)
    saveDeletedConsultationIds(context, current)
  }

  fun removeDeletedConsultationId(context: Context, id: String) {
    if (id.isBlank()) return
    val current = loadDeletedConsultationIds(context)
    if (current.remove(id)) {
      saveDeletedConsultationIds(context, current)
    }
  }

  fun saveDeletedInvoiceIds(context: Context, ids: Set<String>) {
    val arr = JSONArray()
    ids.forEach { arr.put(it) }
    getPrefs(context).edit().putString(KEY_DELETED_INVOICE_IDS, arr.toString()).apply()
  }

  fun loadDeletedInvoiceIds(context: Context): MutableSet<String> {
    val str = getPrefs(context).getString(KEY_DELETED_INVOICE_IDS, null) ?: return mutableSetOf()
    return try {
      val arr = JSONArray(str)
      val set = mutableSetOf<String>()
      for (i in 0 until arr.length()) {
        val id = arr.optString(i)
        if (id.isNotBlank()) set.add(id)
      }
      set
    } catch (_: Exception) {
      mutableSetOf()
    }
  }

  fun addDeletedInvoiceId(context: Context, id: String) {
    if (id.isBlank()) return
    val current = loadDeletedInvoiceIds(context)
    current.add(id)
    saveDeletedInvoiceIds(context, current)
  }

  fun saveDeletedMedicineIds(context: Context, ids: Set<String>) {
    val arr = JSONArray()
    ids.forEach { arr.put(it) }
    getPrefs(context).edit().putString(KEY_DELETED_MEDICINE_IDS, arr.toString()).apply()
  }

  fun loadDeletedMedicineIds(context: Context): MutableSet<String> {
    val str = getPrefs(context).getString(KEY_DELETED_MEDICINE_IDS, null) ?: return mutableSetOf()
    return try {
      val arr = JSONArray(str)
      val set = mutableSetOf<String>()
      for (i in 0 until arr.length()) {
        val id = arr.optString(i)
        if (id.isNotBlank()) set.add(id)
      }
      set
    } catch (_: Exception) {
      mutableSetOf()
    }
  }

  fun addDeletedMedicineId(context: Context, id: String) {
    if (id.isBlank()) return
    val current = loadDeletedMedicineIds(context)
    current.add(id)
    saveDeletedMedicineIds(context, current)
  }

  fun saveDeletedUserIds(context: Context, ids: Set<String>) {
    val arr = JSONArray()
    ids.forEach { arr.put(it) }
    getPrefs(context).edit().putString(KEY_DELETED_USER_IDS, arr.toString()).apply()
  }

  fun loadDeletedUserIds(context: Context): MutableSet<String> {
    val str = getPrefs(context).getString(KEY_DELETED_USER_IDS, null) ?: return mutableSetOf()
    return try {
      val arr = JSONArray(str)
      val set = mutableSetOf<String>()
      for (i in 0 until arr.length()) {
        val id = arr.optString(i)
        if (id.isNotBlank()) set.add(id)
      }
      set
    } catch (_: Exception) {
      mutableSetOf()
    }
  }

  fun addDeletedUserId(context: Context, id: String) {
    if (id.isBlank()) return
    val current = loadDeletedUserIds(context)
    current.add(id)
    saveDeletedUserIds(context, current)
  }

  fun removeDeletedUserId(context: Context, id: String) {
    if (id.isBlank()) return
    val current = loadDeletedUserIds(context)
    if (current.remove(id)) {
      saveDeletedUserIds(context, current)
    }
  }

  fun saveDeletedTreatmentCardIds(context: Context, ids: Set<String>) {
    val arr = JSONArray()
    ids.forEach { arr.put(it) }
    getPrefs(context).edit().putString(KEY_DELETED_TREATMENT_CARD_IDS, arr.toString()).apply()
  }

  fun loadDeletedTreatmentCardIds(context: Context): MutableSet<String> {
    val str = getPrefs(context).getString(KEY_DELETED_TREATMENT_CARD_IDS, null) ?: return mutableSetOf()
    return try {
      val arr = JSONArray(str)
      val set = mutableSetOf<String>()
      for (i in 0 until arr.length()) {
        val id = arr.getString(i)
        if (id.isNotBlank()) set.add(id)
      }
      set
    } catch (_: Exception) {
      mutableSetOf()
    }
  }

  fun addDeletedTreatmentCardId(context: Context, id: String) {
    if (id.isBlank()) return
    val current = loadDeletedTreatmentCardIds(context)
    current.add(id)
    saveDeletedTreatmentCardIds(context, current)
  }

  fun saveDeletedLabOrderIds(context: Context, ids: Set<String>) {
    val arr = JSONArray()
    ids.forEach { arr.put(it) }
    getPrefs(context).edit().putString(KEY_DELETED_LAB_ORDER_IDS, arr.toString()).apply()
  }

  fun loadDeletedLabOrderIds(context: Context): MutableSet<String> {
    val str = getPrefs(context).getString(KEY_DELETED_LAB_ORDER_IDS, null) ?: return mutableSetOf()
    return try {
      val arr = JSONArray(str)
      val set = mutableSetOf<String>()
      for (i in 0 until arr.length()) {
        val id = arr.getString(i)
        if (id.isNotBlank()) set.add(id)
      }
      set
    } catch (_: Exception) {
      mutableSetOf()
    }
  }

  fun addDeletedLabOrderId(context: Context, id: String) {
    if (id.isBlank()) return
    val current = loadDeletedLabOrderIds(context)
    current.add(id)
    saveDeletedLabOrderIds(context, current)
  }

  fun saveDeletedLabInvoiceIds(context: Context, ids: Set<String>) {
    val arr = JSONArray()
    ids.forEach { arr.put(it) }
    getPrefs(context).edit().putString(KEY_DELETED_LAB_INVOICE_IDS, arr.toString()).apply()
  }

  fun loadDeletedLabInvoiceIds(context: Context): MutableSet<String> {
    val str = getPrefs(context).getString(KEY_DELETED_LAB_INVOICE_IDS, null) ?: return mutableSetOf()
    return try {
      val arr = JSONArray(str)
      val set = mutableSetOf<String>()
      for (i in 0 until arr.length()) {
        val id = arr.getString(i)
        if (id.isNotBlank()) set.add(id)
      }
      set
    } catch (_: Exception) {
      mutableSetOf()
    }
  }

  fun addDeletedLabInvoiceId(context: Context, id: String) {
    if (id.isBlank()) return
    val current = loadDeletedLabInvoiceIds(context)
    current.add(id)
    saveDeletedLabInvoiceIds(context, current)
  }

  fun saveDeletedLabTemplateIds(context: Context, ids: Set<String>) {
    val arr = JSONArray()
    ids.forEach { arr.put(it) }
    getPrefs(context).edit().putString(KEY_DELETED_LAB_TEMPLATE_IDS, arr.toString()).apply()
  }

  fun loadDeletedLabTemplateIds(context: Context): MutableSet<String> {
    val str = getPrefs(context).getString(KEY_DELETED_LAB_TEMPLATE_IDS, null) ?: return mutableSetOf()
    return try {
      val arr = JSONArray(str)
      val set = mutableSetOf<String>()
      for (i in 0 until arr.length()) {
        val id = arr.getString(i)
        if (id.isNotBlank()) set.add(id)
      }
      set
    } catch (_: Exception) {
      mutableSetOf()
    }
  }

  fun addDeletedLabTemplateId(context: Context, id: String) {
    if (id.isBlank()) return
    val current = loadDeletedLabTemplateIds(context)
    current.add(id)
    saveDeletedLabTemplateIds(context, current)
  }

  fun removeDeletedLabTemplateId(context: Context, id: String) {
    if (id.isBlank()) return
    val current = loadDeletedLabTemplateIds(context)
    if (current.remove(id)) {
      saveDeletedLabTemplateIds(context, current)
    }
  }

  fun removeDeletedTreatmentCardId(context: Context, id: String) {
    if (id.isBlank()) return
    val current = loadDeletedTreatmentCardIds(context)
    if (current.remove(id)) {
      saveDeletedTreatmentCardIds(context, current)
    }
  }

  // 1. Patients
  fun savePatients(context: Context, list: List<Patient>) {
    val arr = JSONArray()
    list.forEach { p ->
      val obj = JSONObject().apply {
        put("id", p.id)
        put("tokenNumber", p.tokenNumber)
        put("hn", p.hn)
        put("queueNumber", p.queueNumber)
        put("name", p.name)
        put("age", p.age)
        put("gender", p.gender.name)
        put("phone", p.phone)
        put("address", p.address)
        put("status", p.status.name)
        put("registrationTime", p.registrationTime)
        put("notes", p.notes)
        put("chiefComplaint", p.chiefComplaint)
        put("followUpDueDate", p.followUpDueDate ?: "")
        put("isReminderSent", p.isReminderSent)
        put("isFollowUp", p.isFollowUp)
        put("followUpReason", p.followUpReason)
        put("bloodType", p.bloodType)
        put("knownAllergies", JSONArray(p.knownAllergies))
        put("chronicDiseases", JSONArray(p.chronicDiseases))

        val v = JSONObject().apply {
          put("bp", p.vitals.bloodPressure)
          put("pr", p.vitals.pulseRate)
          put("temp", p.vitals.temperatureCelsius)
          put("spo2", p.vitals.oxygenSaturation)
          put("weight", p.vitals.weightKg)
          put("rbs", p.vitals.rbs)
          put("height", p.vitals.heightCm)
        }
        put("vitals", v)
      }
      arr.put(obj)
    }
    getPrefs(context).edit().putString(KEY_PATIENTS, arr.toString()).apply()
  }

  fun loadPatients(context: Context): List<Patient>? {
    val str = getPrefs(context).getString(KEY_PATIENTS, null) ?: return null
    return try {
      val arr = JSONArray(str)
      val list = mutableListOf<Patient>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val vObj = o.optJSONObject("vitals")
        val vitals = if (vObj != null) {
          VitalSigns(
            bloodPressure = vObj.optString("bp", "120/80 mmHg"),
            pulseRate = vObj.optInt("pr", 76),
            temperatureCelsius = vObj.optDouble("temp", 98.4),
            oxygenSaturation = vObj.optInt("spo2", 98),
            weightKg = vObj.optDouble("weight", 60.0),
            rbs = if (vObj.has("rbs") && !vObj.isNull("rbs")) vObj.getDouble("rbs") else null,
            heightCm = vObj.optDouble("height", 165.0)
          )
        } else VitalSigns()

        val allergies = mutableListOf<String>()
        val aArr = o.optJSONArray("knownAllergies")
        if (aArr != null) {
          for (j in 0 until aArr.length()) allergies.add(aArr.getString(j))
        }

        val chronics = mutableListOf<String>()
        val cArr = o.optJSONArray("chronicDiseases")
        if (cArr != null) {
          for (j in 0 until cArr.length()) chronics.add(cArr.getString(j))
        }

        val status = try {
          QueueStatus.valueOf(o.optString("status", "WAITING"))
        } catch (_: Exception) {
          QueueStatus.WAITING
        }

        val gender = try {
          Gender.valueOf(o.optString("gender", "MALE"))
        } catch (_: Exception) {
          Gender.MALE
        }

        list.add(
          Patient(
            id = o.optString("id"),
            tokenNumber = o.optInt("tokenNumber", i + 1),
            hn = o.optString("hn", "HN-${i + 1000}"),
            queueNumber = o.optInt("queueNumber", o.optInt("tokenNumber", i + 1)),
            name = o.optString("name", "Unnamed"),
            age = o.optInt("age", 30),
            gender = gender,
            phone = o.optString("phone", ""),
            address = o.optString("address", ""),
            status = status,
            registrationTime = o.optString("registrationTime", ""),
            vitals = vitals,
            knownAllergies = allergies,
            chronicDiseases = chronics,
            notes = o.optString("notes", ""),
            chiefComplaint = o.optString("chiefComplaint", ""),
            followUpDueDate = o.optString("followUpDueDate").ifBlank { null },
            isReminderSent = o.optBoolean("isReminderSent", false),
            isFollowUp = o.optBoolean("isFollowUp", false),
            followUpReason = o.optString("followUpReason", ""),
            bloodType = o.optString("bloodType", "")
          )
        )
      }
      list
    } catch (_: Exception) {
      null
    }
  }

  // 2. Medicines
  fun saveMedicines(context: Context, list: List<Medicine>) {
    val arr = JSONArray()
    list.forEach { m ->
      val obj = JSONObject().apply {
        put("id", m.id)
        put("name", m.name)
        put("genericName", m.genericName)
        put("dosageForm", m.dosageForm)
        put("category", m.category)
        put("unitType", m.unitType)
        put("medicineType", m.effectiveMedicineType)
        put("minStockThreshold", m.minStockThreshold)
        put("profitMarginPercent", m.profitMarginPercent)
        put("isAllergyWarning", m.isAllergyWarning)
        put("primarySupplier", m.primarySupplier)
        put("updatedAt", m.updatedAt)
        if (m.customSellingPrice != null && m.customSellingPrice > 0.0) {
          put("customSellingPrice", m.customSellingPrice)
        }

        val bArr = JSONArray()
        m.batches.forEach { b ->
          val bObj = JSONObject().apply {
            put("batchNumber", b.batchNumber)
            put("expiryDate", b.expiryDate)
            put("quantity", b.quantity)
            put("costPricePerUnit", b.costPricePerUnit)
            put("supplierName", b.supplierName ?: "")
            put("lastUpdated", b.lastUpdated)
          }
          bArr.put(bObj)
        }
        put("batches", bArr)
      }
      arr.put(obj)
    }
    getPrefs(context).edit().putString(KEY_MEDICINES, arr.toString()).apply()
  }

  fun loadMedicines(context: Context): List<Medicine>? {
    val str = getPrefs(context).getString(KEY_MEDICINES, null) ?: return null
    return try {
      val arr = JSONArray(str)
      val list = mutableListOf<Medicine>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val bArr = o.optJSONArray("batches")
        val batches = mutableListOf<StockBatch>()
        if (bArr != null) {
          for (j in 0 until bArr.length()) {
            val bo = bArr.getJSONObject(j)
            batches.add(
              StockBatch(
                batchNumber = bo.optString("batchNumber"),
                expiryDate = bo.optString("expiryDate"),
                quantity = maxOf(0.0, bo.optDouble("quantity", 0.0)),
                costPricePerUnit = bo.optDouble("costPricePerUnit", 0.0),
                supplierName = if (bo.has("supplierName") && !bo.isNull("supplierName")) bo.optString("supplierName") else null,
                lastUpdated = bo.optLong("lastUpdated", System.currentTimeMillis())
              )
            )
          }
        }
        list.add(
          Medicine(
            id = o.optString("id"),
            name = o.optString("name"),
            genericName = o.optString("genericName"),
            dosageForm = o.optString("dosageForm"),
            category = o.optString("category"),
            unitType = o.optString("unitType", "Strip"),
            batches = batches,
            minStockThreshold = o.optInt("minStockThreshold", 20),
            profitMarginPercent = o.optDouble("profitMarginPercent", 25.0),
            isAllergyWarning = o.optBoolean("isAllergyWarning", false),
            primarySupplier = o.optString("primarySupplier", ""),
            medicineType = o.optString("medicineType", ""),
            customSellingPrice = if (o.has("customSellingPrice") && !o.isNull("customSellingPrice")) o.getDouble("customSellingPrice") else null,
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
          )
        )
      }
      list
    } catch (_: Exception) {
      null
    }
  }

  fun saveMedicineCategories(context: Context, categories: List<String>) {
    val arr = JSONArray()
    categories.forEach { arr.put(it) }
    getPrefs(context).edit().putString(KEY_MEDICINE_CATEGORIES, arr.toString()).apply()
  }

  fun loadMedicineCategories(context: Context): List<String>? {
    val str = getPrefs(context).getString(KEY_MEDICINE_CATEGORIES, null) ?: return null
    return try {
      val arr = JSONArray(str)
      val list = mutableListOf<String>()
      for (i in 0 until arr.length()) {
        val s = arr.optString(i)
        if (s.isNotBlank()) list.add(s)
      }
      list
    } catch (_: Exception) {
      null
    }
  }

  fun saveMedicineUnits(context: Context, units: List<String>) {
    val arr = JSONArray()
    units.forEach { arr.put(it) }
    getPrefs(context).edit().putString(KEY_MEDICINE_UNITS, arr.toString()).apply()
  }

  fun loadMedicineUnits(context: Context): List<String>? {
    val str = getPrefs(context).getString(KEY_MEDICINE_UNITS, null) ?: return null
    return try {
      val arr = JSONArray(str)
      val list = mutableListOf<String>()
      for (i in 0 until arr.length()) {
        val s = arr.optString(i)
        if (s.isNotBlank()) list.add(s)
      }
      list
    } catch (_: Exception) {
      null
    }
  }

  
  fun serializeTreatmentCard(card: TreatmentCard): JSONObject {
    return JSONObject().apply {
      put("id", card.id)
      put("patientId", card.patientId)
      put("patientName", card.patientName)
      put("patientHn", card.patientHn)
      put("doctorName", card.doctorName)
      put("prescribedDate", card.prescribedDate)
      put("medicationId", card.medicationId)
      put("medicationName", card.medicationName)
      put("dosage", card.dosage)
      put("route", card.route.name)
      put("customRoute", card.customRoute)
      put("frequency", card.frequency)
      put("totalDays", card.totalDays)
      put("totalSessions", card.totalSessions)
      put("instructions", card.instructions)
      put("sessionFee", card.sessionFee)
      put("medicationFee", card.medicationFee)
      put("isBilledPerSession", card.isBilledPerSession)
      put("isPayPerVisit", card.isPayPerVisit)
      put("isPrepaidFullCourse", card.isPrepaidFullCourse)
      put("cardStatus", card.cardStatus.name)
      put("discontinueReason", card.discontinueReason)
      put("discontinuedBy", card.discontinuedBy)
      put("discontinuedAt", card.discontinuedAt)
      put("notes", card.notes)
      put("isCocktail", card.isCocktail)
      put("isPatientSupplied", card.isPatientSupplied)

      val ckArr = JSONArray()
      card.cocktailItems.forEach { item ->
        val ckObj = JSONObject().apply {
          put("id", item.id)
          put("medicineId", item.medicineId)
          put("name", item.name)
          put("dosage", item.dosage)
          put("quantity", item.quantity)
          put("unitPrice", item.unitPrice)
        }
        ckArr.put(ckObj)
      }
      put("cocktailItems", ckArr)

      val sArr = JSONArray()
      card.sessions.forEach { s ->
        val sObj = JSONObject().apply {
          put("id", s.id)
          put("sessionNumber", s.sessionNumber)
          put("scheduledDate", s.scheduledDate)
          put("scheduledTime", s.scheduledTime)
          put("administeredAt", s.administeredAt ?: "")
          put("administeredBy", s.administeredBy)
          put("status", s.status.name)
          put("isClinicMed", s.isClinicMed)
          put("isPrepaid", s.isPrepaid)
          put("medicationFee", s.medicationFee)
          put("sessionFee", s.sessionFee)
          put("invoiceId", s.invoiceId ?: "")
          put("notes", s.notes)

          val cArr = JSONArray()
          s.consumables.forEach { c ->
            val cObj = JSONObject().apply {
              put("id", c.id)
              put("medicineId", c.medicineId ?: "")
              put("name", c.name)
              put("quantity", c.quantity)
              put("unitPrice", c.unitPrice)
            }
            cArr.put(cObj)
          }
          put("consumables", cArr)
        }
        sArr.put(sObj)
      }
      put("sessions", sArr)
    }
  }

  fun parseTreatmentCard(o: JSONObject): TreatmentCard {
    val sArr = o.optJSONArray("sessions")
    val sessions = mutableListOf<TreatmentSession>()
    if (sArr != null) {
      for (j in 0 until sArr.length()) {
        val so = sArr.getJSONObject(j)
        val cArr = so.optJSONArray("consumables")
        val consumables = mutableListOf<TreatmentConsumable>()
        if (cArr != null) {
          for (k in 0 until cArr.length()) {
            val co = cArr.getJSONObject(k)
            consumables.add(
              TreatmentConsumable(
                id = co.optString("id", UUID.randomUUID().toString()),
                medicineId = co.optString("medicineId"),
                name = co.optString("name"),
                quantity = co.optInt("quantity", 1),
                unitPrice = co.optDouble("unitPrice", 0.0)
              )
            )
          }
        }
        val status = try {
          TreatmentStatus.valueOf(so.optString("status", "PENDING"))
        } catch (_: Exception) {
          TreatmentStatus.PENDING
        }
        sessions.add(
          TreatmentSession(
            id = so.optString("id", UUID.randomUUID().toString()),
            sessionNumber = so.optInt("sessionNumber", j + 1),
            scheduledDate = so.optString("scheduledDate"),
            scheduledTime = so.optString("scheduledTime", "08:00 AM"),
            administeredAt = so.optString("administeredAt").ifBlank { null },
            administeredBy = so.optString("administeredBy"),
            status = status,
            isClinicMed = so.optBoolean("isClinicMed", true),
            isPrepaid = so.optBoolean("isPrepaid", false),
            medicationFee = so.optDouble("medicationFee", 0.0),
            sessionFee = so.optDouble("sessionFee", 3000.0),
            consumables = consumables,
            invoiceId = so.optString("invoiceId").ifBlank { null },
            notes = so.optString("notes")
          )
        )
      }
    }
    val route = try {
      TreatmentRoute.valueOf(o.optString("route", "IM"))
    } catch (_: Exception) {
      TreatmentRoute.IM
    }
    val cardStatus = try {
      TreatmentStatus.valueOf(o.optString("cardStatus", "IN_PROGRESS"))
    } catch (_: Exception) {
      TreatmentStatus.IN_PROGRESS
    }
    val isCocktail = o.optBoolean("isCocktail", false)
    val ckArr = o.optJSONArray("cocktailItems")
    val cocktailItems = mutableListOf<CocktailDrugItem>()
    if (ckArr != null) {
      for (j in 0 until ckArr.length()) {
        val cko = ckArr.getJSONObject(j)
        cocktailItems.add(
          CocktailDrugItem(
            id = cko.optString("id", UUID.randomUUID().toString()),
            medicineId = cko.optString("medicineId"),
            name = cko.optString("name"),
            dosage = cko.optString("dosage"),
            quantity = cko.optInt("quantity", 1),
            unitPrice = cko.optDouble("unitPrice", 0.0)
          )
        )
      }
    }

    return TreatmentCard(
      id = o.optString("id"),
      patientId = o.optString("patientId"),
      patientName = o.optString("patientName"),
      patientHn = o.optString("patientHn"),
      doctorName = o.optString("doctorName"),
      prescribedDate = o.optString("prescribedDate"),
      medicationId = o.optString("medicationId"),
      medicationName = o.optString("medicationName"),
      dosage = o.optString("dosage"),
      route = route,
      customRoute = o.optString("customRoute", ""),
      frequency = o.optString("frequency", "Stat"),
      totalDays = o.optInt("totalDays", 3),
      totalSessions = o.optInt("totalSessions", 6),
      sessions = sessions,
      instructions = o.optString("instructions"),
      sessionFee = o.optDouble("sessionFee", 3000.0),
      medicationFee = o.optDouble("medicationFee", 0.0),
      isBilledPerSession = o.optBoolean("isBilledPerSession", true),
      isPayPerVisit = o.optBoolean("isPayPerVisit", true),
      isPrepaidFullCourse = o.optBoolean("isPrepaidFullCourse", false),
      isCocktail = isCocktail,
      cocktailItems = cocktailItems,
      isPatientSupplied = o.optBoolean("isPatientSupplied", false),
      cardStatus = cardStatus,
      discontinueReason = o.optString("discontinueReason"),
      discontinuedBy = o.optString("discontinuedBy"),
      discontinuedAt = o.optString("discontinuedAt"),
      notes = o.optString("notes")
    )
  }

  fun serializeConsultationRecord(c: ConsultationRecord): JSONObject {
    return JSONObject().apply {
      put("id", c.id)
      put("patientId", c.patientId)
      put("patientHn", c.patientHn)
      put("patientName", c.patientName)
      put("patientAddress", c.patientAddress)
      put("doctorName", c.doctorName)
      put("doctorDegree", c.doctorDegree)
      put("doctorSama", c.doctorSama)
      put("subjective", c.subjective)
      put("objective", c.objective)
      put("assessment", c.assessment)
      put("plan", c.plan)
      put("diagnosisList", JSONArray(c.diagnosisList))
      put("consultationFee", c.consultationFee)
      put("canvasNotes", c.canvasNotes)
      put("followUpAppointment", c.followUpAppointment)
      put("followUpDueDate", c.followUpDueDate ?: "")
      put("nextVaccineSchedule", c.nextVaccineSchedule)
      put("patientInstructions", c.patientInstructions)
      put("timestamp", c.timestamp)

      val rxArr = JSONArray()
      c.prescriptions.forEach { rx ->
        val rObj = JSONObject().apply {
          put("medicineId", rx.medicineId)
          put("medicineName", rx.medicineName)
          put("name", rx.name)
          put("genericName", rx.genericName)
          put("dosage", rx.dosage)
          put("frequency", rx.frequency)
          put("duration", rx.duration)
          put("quantity", rx.quantity)
          put("unitPrice", rx.unitPrice)
          put("instructions", rx.instructions)
          put("isExternal", rx.isExternal)
          put("isCst", rx.isCst)
        }
        rxArr.put(rObj)
      }
      put("prescriptions", rxArr)

      val procArr = JSONArray()
      c.selectedProcedures.forEach { p ->
        val pObj = JSONObject().apply {
          put("id", p.id)
          put("code", p.code)
          put("name", p.name)
          put("category", p.category)
          put("price", p.price)
          put("standardFee", p.standardFee)
          put("consumableCost", p.consumableCost)
          put("notes", p.notes)
          put("dateTime", p.dateTime)
          put("description", p.description)

          val consArr = JSONArray()
          p.consumableItems.forEach { cons ->
            val cObj = JSONObject().apply {
              put("id", cons.id)
              put("name", cons.name)
              put("quantity", cons.quantity)
              put("unitPrice", cons.unitPrice)
              put("totalPrice", cons.totalPrice)
              put("unitType", cons.unitType)
              put("medicineId", cons.medicineId ?: "")
            }
            consArr.put(cObj)
          }
          put("consumableItems", consArr)
        }
        procArr.put(pObj)
      }
      put("selectedProcedures", procArr)

      val toArr = JSONArray()
      c.treatmentOrderDetails.forEach { toArr.put(it) }
      put("treatmentOrderDetails", toArr)

      val dtcArr = JSONArray()
      c.draftTreatmentCards.forEach { card ->
        dtcArr.put(serializeTreatmentCard(card))
      }
      put("draftTreatmentCards", dtcArr)

      put("suggestedInvestigations", JSONArray(c.suggestedInvestigations))

      val vObj = JSONObject().apply {
        put("bloodPressure", c.vitals.bloodPressure)
        put("pulseRate", c.vitals.pulseRate)
        put("temperatureCelsius", c.vitals.temperatureCelsius)
        put("oxygenSaturation", c.vitals.oxygenSaturation)
        put("weightKg", c.vitals.weightKg)
        c.vitals.rbs?.let { put("rbs", it) }
      }
      put("vitals", vObj)

      val attArr = JSONArray()
      c.attachments.forEach { a ->
        val aObj = JSONObject().apply {
          put("id", a.id)
          put("title", a.title)
          put("category", a.category)
          put("date", a.date)
          put("imageUri", a.imageUri)
          put("filePath", a.filePath)
          put("fileType", a.fileType)
          put("fileName", a.fileName)
          put("notes", a.notes)
        }
        attArr.put(aObj)
      }
      put("attachments", attArr)
    }
  }

  fun parseConsultationRecordObject(o: JSONObject): ConsultationRecord {
    val dArr = o.optJSONArray("diagnosisList")
    val diagnoses = mutableListOf<String>()
    if (dArr != null) {
      for (j in 0 until dArr.length()) diagnoses.add(dArr.getString(j))
    }

    val rxArr = o.optJSONArray("prescriptions")
    val prescriptions = mutableListOf<PrescribedDrug>()
    if (rxArr != null) {
      for (j in 0 until rxArr.length()) {
        val ro = rxArr.getJSONObject(j)
        val n = ro.optString("name")
        val mn = ro.optString("medicineName")
        val effectiveN = if (n.isNotBlank()) n else mn
        val effectiveMn = if (mn.isNotBlank()) mn else effectiveN
        prescriptions.add(
          PrescribedDrug(
            medicineId = ro.optString("medicineId"),
            medicineName = effectiveMn,
            name = effectiveN,
            genericName = ro.optString("genericName", ""),
            dosage = ro.optString("dosage"),
            frequency = ro.optString("frequency"),
            duration = ro.optString("duration"),
            quantity = ro.optInt("quantity", 1),
            unitPrice = ro.optDouble("unitPrice", 0.0),
            instructions = ro.optString("instructions"),
            isExternal = ro.optBoolean("isExternal", false),
            isCst = ro.optBoolean("isCst", false)
          )
        )
      }
    }

    val procArr = o.optJSONArray("selectedProcedures")
    val procedures = mutableListOf<ProcedureItem>()
    if (procArr != null) {
      for (j in 0 until procArr.length()) {
        val po = procArr.getJSONObject(j)
        val consList = mutableListOf<ProcedureConsumable>()
        val consArr = po.optJSONArray("consumableItems")
        if (consArr != null) {
          for (k in 0 until consArr.length()) {
            val co = consArr.getJSONObject(k)
            consList.add(
              ProcedureConsumable(
                id = co.optString("id", UUID.randomUUID().toString()),
                name = co.optString("name"),
                quantity = co.optInt("quantity", 1),
                unitPrice = co.optDouble("unitPrice", 0.0),
                unitType = co.optString("unitType", "pcs"),
                medicineId = co.optString("medicineId").ifBlank { null }
              )
            )
          }
        }
        procedures.add(
          ProcedureItem(
            id = po.optString("id"),
            code = po.optString("code", po.optString("id").take(6).uppercase()),
            name = po.optString("name"),
            category = po.optString("category"),
            price = po.optDouble("price", 0.0),
            standardFee = po.optDouble("standardFee", po.optDouble("price", 0.0)),
            consumableCost = po.optDouble("consumableCost", 0.0),
            notes = po.optString("notes"),
            dateTime = po.optString("dateTime"),
            description = po.optString("description"),
            consumableItems = consList
          )
        )
      }
    }

    val dtcArr = o.optJSONArray("draftTreatmentCards")
    val draftCards = mutableListOf<TreatmentCard>()
    if (dtcArr != null) {
      for (j in 0 until dtcArr.length()) {
        val dco = dtcArr.getJSONObject(j)
        draftCards.add(parseTreatmentCard(dco))
      }
    }

    val attArr = o.optJSONArray("attachments")
    val attachments = mutableListOf<MedicalAttachment>()
    if (attArr != null) {
      for (j in 0 until attArr.length()) {
        val ao = attArr.getJSONObject(j)
        attachments.add(
          MedicalAttachment(
            id = ao.optString("id", UUID.randomUUID().toString()),
            title = ao.optString("title"),
            category = ao.optString("category", "Lab Report"),
            date = ao.optString("date"),
            imageUri = ao.optString("imageUri"),
            filePath = ao.optString("filePath", ao.optString("imageUri")),
            fileType = ao.optString("fileType", "Image"),
            fileName = ao.optString("fileName", ao.optString("title")),
            notes = ao.optString("notes")
          )
        )
      }
    }

    val toArr = o.optJSONArray("treatmentOrderDetails")
    val treatmentOrderDetails = mutableListOf<String>()
    if (toArr != null) {
      for (j in 0 until toArr.length()) treatmentOrderDetails.add(toArr.getString(j))
    }

    val invArr = o.optJSONArray("suggestedInvestigations")
    val suggestedInvestigations = mutableListOf<String>()
    if (invArr != null) {
      for (j in 0 until invArr.length()) suggestedInvestigations.add(invArr.getString(j))
    }

    val vo = o.optJSONObject("vitals")
    val vitals = if (vo != null) {
      VitalSigns(
        bloodPressure = vo.optString("bloodPressure", "120/80 mmHg"),
        pulseRate = vo.optInt("pulseRate", 76),
        temperatureCelsius = vo.optDouble("temperatureCelsius", 36.9),
        oxygenSaturation = vo.optInt("oxygenSaturation", 98),
        weightKg = vo.optDouble("weightKg", 0.0),
        rbs = if (vo.has("rbs")) vo.optDouble("rbs") else null
      )
    } else VitalSigns()

    return ConsultationRecord(
      id = o.optString("id"),
      patientId = o.optString("patientId"),
      patientName = o.optString("patientName"),
      patientAddress = o.optString("patientAddress"),
      doctorName = o.optString("doctorName"),
      doctorDegree = o.optString("doctorDegree"),
      doctorSama = o.optString("doctorSama"),
      subjective = o.optString("subjective"),
      objective = o.optString("objective"),
      assessment = o.optString("assessment"),
      plan = o.optString("plan"),
      diagnosisList = diagnoses,
      prescriptions = prescriptions,
      selectedProcedures = procedures,
      suggestedInvestigations = suggestedInvestigations,
      treatmentOrderDetails = treatmentOrderDetails,
      draftTreatmentCards = draftCards,
      consultationFee = o.optDouble("consultationFee", 8000.0),
      canvasNotes = o.optString("canvasNotes"),
      followUpAppointment = o.optString("followUpAppointment"),
      followUpDueDate = o.optString("followUpDueDate").ifBlank { null },
      nextVaccineSchedule = o.optString("nextVaccineSchedule"),
      patientInstructions = o.optString("patientInstructions"),
      attachments = attachments,
      vitals = vitals,
      timestamp = o.optString("timestamp")
    )
  }

  // 3. Consultations
  fun saveConsultations(context: Context, list: List<ConsultationRecord>) {
    val arr = JSONArray()
    list.forEach { c ->
      arr.put(serializeConsultationRecord(c))
    }
    getPrefs(context).edit().putString(KEY_CONSULTATIONS, arr.toString()).apply()
  }

  fun loadConsultations(context: Context): List<ConsultationRecord>? {
    val str = getPrefs(context).getString(KEY_CONSULTATIONS, null) ?: return null
    return try {
      val arr = JSONArray(str)
      val list = mutableListOf<ConsultationRecord>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        list.add(parseConsultationRecordObject(o))
      }
      list
    } catch (_: Exception) {
      null
    }
  }

  // 3.5 Persistent Consultation Drafts & Selected Patient ID (Guarantees no lost drafts on app exit)
  fun saveSelectedPatientId(context: Context, patientId: String?) {
    getPrefs(context).edit().putString(KEY_SELECTED_PATIENT_ID, patientId ?: "").apply()
  }

  fun loadSelectedPatientId(context: Context): String? {
    val str = getPrefs(context).getString(KEY_SELECTED_PATIENT_ID, null)
    return if (str.isNullOrBlank()) null else str
  }

  fun saveDraftConsultations(context: Context, drafts: Map<String, ConsultationRecord>) {
    val arr = JSONArray()
    drafts.values.forEach { c ->
      arr.put(serializeConsultationRecord(c))
    }
    getPrefs(context).edit().putString(KEY_DRAFT_CONSULTATIONS, arr.toString()).apply()
  }

  fun loadDraftConsultations(context: Context): Map<String, ConsultationRecord> {
    val str = getPrefs(context).getString(KEY_DRAFT_CONSULTATIONS, null) ?: return emptyMap()
    return try {
      val arr = JSONArray(str)
      val map = mutableMapOf<String, ConsultationRecord>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val c = parseConsultationRecordObject(o)
        if (c.patientId.isNotBlank()) {
          map[c.patientId] = c
        }
      }
      map
    } catch (_: Exception) {
      emptyMap()
    }
  }

  // 4. Invoices
  fun saveInvoices(context: Context, list: List<Invoice>) {
    val arr = JSONArray()
    list.forEach { inv ->
      val obj = JSONObject().apply {
        put("id", inv.id)
        put("invoiceNumber", inv.invoiceNumber)
        put("consultationId", inv.consultationId)
        put("patientId", inv.patientId)
        put("patientName", inv.patientName)
        put("consultationFee", inv.consultationFee)
        put("serviceFee", inv.serviceFee)
        put("discount", inv.discount)
        put("tax", inv.tax)
        put("totalAmount", inv.totalAmount)
        put("paymentMethod", inv.paymentMethod.name)
        put("paymentStatus", inv.paymentStatus)
        put("paidAmount", inv.paidAmount)
        put("changeAmount", inv.changeAmount)
        put("cashierName", inv.cashierName)
        put("timestamp", inv.timestamp)
        put("isInventoryDeducted", inv.isInventoryDeducted)
        put("isPrescriptionsDeducted", inv.isPrescriptionsDeducted)
        val dedObj = JSONObject()
        inv.deductedDrugQuantities.forEach { (k, v) -> dedObj.put(k, v) }
        put("deductedDrugQuantities", dedObj)
        put("discountPercent", inv.discountPercent)
        put("doctorFeeDiscount", inv.doctorFeeDiscount)
        put("pharmacyDiscount", inv.pharmacyDiscount)
        put("procedureDiscount", inv.procedureDiscount)

        val itemsArr = JSONArray()
        inv.items.forEach { item ->
          val iObj = JSONObject().apply {
            put("name", item.name)
            put("quantity", item.quantity)
            put("unitPrice", item.unitPrice)
            put("totalPrice", item.totalPrice)
            put("isProcedure", item.isProcedure)
          }
          itemsArr.put(iObj)
        }
        put("items", itemsArr)
      }
      arr.put(obj)
    }
    getPrefs(context).edit().putString(KEY_INVOICES, arr.toString()).apply()
  }

  fun loadInvoices(context: Context): List<Invoice>? {
    val str = getPrefs(context).getString(KEY_INVOICES, null) ?: return null
    return try {
      val arr = JSONArray(str)
      val list = mutableListOf<Invoice>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val itemsArr = o.optJSONArray("items")
        val items = mutableListOf<InvoiceItem>()
        if (itemsArr != null) {
          for (j in 0 until itemsArr.length()) {
            val io = itemsArr.getJSONObject(j)
            items.add(
              InvoiceItem(
                name = io.optString("name"),
                quantity = io.optInt("quantity", 1),
                unitPrice = io.optDouble("unitPrice", 0.0),
                totalPrice = io.optDouble("totalPrice", 0.0),
                isProcedure = io.optBoolean("isProcedure", false)
              )
            )
          }
        }
        val dedMap = mutableMapOf<String, Double>()
        val dObj = o.optJSONObject("deductedDrugQuantities")
        if (dObj != null) {
          val itKeys = dObj.keys()
          while (itKeys.hasNext()) {
            val k = itKeys.next()
            dedMap[k] = dObj.optDouble(k, 0.0)
          }
        }

        list.add(
          Invoice(
            id = o.optString("id"),
            invoiceNumber = o.optString("invoiceNumber"),
            consultationId = o.optString("consultationId"),
            patientId = o.optString("patientId"),
            patientName = o.optString("patientName"),
            items = items,
            consultationFee = o.optDouble("consultationFee", 8000.0),
            serviceFee = o.optDouble("serviceFee", 0.0),
            discount = o.optDouble("discount", 0.0),
            tax = o.optDouble("tax", 0.0),
            totalAmount = o.optDouble("totalAmount", 0.0),
            paymentMethod = PaymentMethod.fromString(o.optString("paymentMethod", "Cash")),
            paymentStatus = o.optString("paymentStatus", "Paid"),
            paidAmount = o.optDouble("paidAmount", 0.0),
            changeAmount = o.optDouble("changeAmount", 0.0),
            cashierName = o.optString("cashierName", "Staff"),
            timestamp = o.optString("timestamp"),
            isInventoryDeducted = o.optBoolean("isInventoryDeducted", false),
            isPrescriptionsDeducted = o.optBoolean("isPrescriptionsDeducted", false),
            deductedDrugQuantities = dedMap,
            discountPercent = o.optDouble("discountPercent", 0.0),
            doctorFeeDiscount = o.optDouble("doctorFeeDiscount", 0.0),
            pharmacyDiscount = o.optDouble("pharmacyDiscount", 0.0),
            procedureDiscount = o.optDouble("procedureDiscount", 0.0)
          )
        )
      }
      list
    } catch (_: Exception) {
      null
    }
  }

  // 5. Users
  fun saveUsers(context: Context, list: List<UserAccount>) {
    val arr = JSONArray()
    list.forEach { u ->
      val obj = JSONObject().apply {
        put("id", u.id)
        put("username", u.username)
        put("fullName", u.fullName)
        put("role", u.role.name)
        put("samaNumber", u.samaNumber)
        put("degree", u.degree)
        put("pinCode", u.pinCode)
        put("passwordHash", u.passwordHash)
        put("isActive", u.isActive)
        put("phone", u.phone)
        put("email", u.email)
        put("department", u.department)
        val permObj = JSONObject().apply {
          put("queueAccess", u.customPermissions.queueAccess.name)
          put("doctorEmrAccess", u.customPermissions.doctorEmrAccess.name)
          put("pharmacyAccess", u.customPermissions.pharmacyAccess.name)
          put("billingAccess", u.customPermissions.billingAccess.name)
          put("treatmentAccess", u.customPermissions.treatmentAccess.name)
          put("proceduresAccess", u.customPermissions.proceduresAccess.name)
          put("inventoryAccess", u.customPermissions.inventoryAccess.name)
          put("financialLedgerAccess", u.customPermissions.financialLedgerAccess.name)
          put("medicalRecordsAccess", u.customPermissions.medicalRecordsAccess.name)
          put("userManagementAccess", u.customPermissions.userManagementAccess.name)
        }
        put("customPermissions", permObj)
      }
      arr.put(obj)
    }
    getPrefs(context).edit().putString(KEY_USERS, arr.toString()).apply()
  }

  fun loadUsers(context: Context): List<UserAccount>? {
    val str = getPrefs(context).getString(KEY_USERS, null) ?: return null
    val deletedUsers = loadDeletedUserIds(context)
    return try {
      val arr = JSONArray(str)
      val list = mutableListOf<UserAccount>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val role = try {
          UserRole.valueOf(o.optString("role", "DOCTOR"))
        } catch (_: Exception) {
          UserRole.DOCTOR
        }
        val passHash = o.optString("passwordHash", o.optString("pinCode", "123456"))
        val defaultPerms = UserRolePermissions.defaultFor(role)
        val permObj = o.optJSONObject("customPermissions")
        val customPerms = if (permObj != null) {
          UserRolePermissions(
            queueAccess = TabAccessLevel.fromCode(permObj.optString("queueAccess"), defaultPerms.queueAccess),
            doctorEmrAccess = TabAccessLevel.fromCode(permObj.optString("doctorEmrAccess"), defaultPerms.doctorEmrAccess),
            pharmacyAccess = TabAccessLevel.fromCode(permObj.optString("pharmacyAccess"), defaultPerms.pharmacyAccess),
            billingAccess = TabAccessLevel.fromCode(permObj.optString("billingAccess"), defaultPerms.billingAccess),
            treatmentAccess = TabAccessLevel.fromCode(permObj.optString("treatmentAccess"), defaultPerms.treatmentAccess),
            proceduresAccess = TabAccessLevel.fromCode(permObj.optString("proceduresAccess"), defaultPerms.proceduresAccess),
            inventoryAccess = TabAccessLevel.fromCode(permObj.optString("inventoryAccess"), defaultPerms.inventoryAccess),
            financialLedgerAccess = TabAccessLevel.fromCode(permObj.optString("financialLedgerAccess"), defaultPerms.financialLedgerAccess),
            medicalRecordsAccess = TabAccessLevel.fromCode(permObj.optString("medicalRecordsAccess"), defaultPerms.medicalRecordsAccess),
            userManagementAccess = TabAccessLevel.fromCode(permObj.optString("userManagementAccess"), defaultPerms.userManagementAccess)
          )
        } else {
          defaultPerms
        }
        list.add(
          UserAccount(
            id = o.optString("id"),
            username = o.optString("username"),
            fullName = o.optString("fullName"),
            role = role,
            samaNumber = o.optString("samaNumber"),
            degree = o.optString("degree"),
            pinCode = o.optString("pinCode", "123456"),
            passwordHash = passHash,
            isActive = o.optBoolean("isActive", true),
            phone = o.optString("phone", ""),
            email = o.optString("email", ""),
            department = o.optString("department", ""),
            customPermissions = customPerms
          )
        )
      }
      list.filterNot { deletedUsers.contains(it.id) || deletedUsers.contains(it.username.lowercase()) }
    } catch (_: Exception) {
      null
    }
  }

  // 6. Day-Care Treatment Cards
  fun saveTreatmentCards(context: Context, list: List<TreatmentCard>) {
    val arr = JSONArray()
    list.forEach { card ->
      val obj = JSONObject().apply {
        put("id", card.id)
        put("patientId", card.patientId)
        put("patientName", card.patientName)
        put("patientHn", card.patientHn)
        put("doctorName", card.doctorName)
        put("prescribedDate", card.prescribedDate)
        put("medicationId", card.medicationId)
        put("medicationName", card.medicationName)
        put("dosage", card.dosage)
        put("route", card.route.name)
        put("frequency", card.frequency)
        put("totalDays", card.totalDays)
        put("totalSessions", card.totalSessions)
        put("instructions", card.instructions)
        put("sessionFee", card.sessionFee)
        put("medicationFee", card.medicationFee)
        put("isBilledPerSession", card.isBilledPerSession)
        put("isPayPerVisit", card.isPayPerVisit)
        put("isPrepaidFullCourse", card.isPrepaidFullCourse)
        put("cardStatus", card.cardStatus.name)
        put("discontinueReason", card.discontinueReason)
        put("discontinuedBy", card.discontinuedBy)
        put("discontinuedAt", card.discontinuedAt)
        put("notes", card.notes)
        put("isCocktail", card.isCocktail)
        put("isPatientSupplied", card.isPatientSupplied)

        val ckArr = JSONArray()
        card.cocktailItems.forEach { item ->
          val ckObj = JSONObject().apply {
            put("id", item.id)
            put("medicineId", item.medicineId)
            put("name", item.name)
            put("dosage", item.dosage)
            put("quantity", item.quantity)
            put("unitPrice", item.unitPrice)
          }
          ckArr.put(ckObj)
        }
        put("cocktailItems", ckArr)

        val sArr = JSONArray()
        card.sessions.forEach { s ->
          val sObj = JSONObject().apply {
            put("id", s.id)
            put("sessionNumber", s.sessionNumber)
            put("scheduledDate", s.scheduledDate)
            put("scheduledTime", s.scheduledTime)
            put("administeredAt", s.administeredAt ?: "")
            put("administeredBy", s.administeredBy)
            put("status", s.status.name)
            put("isClinicMed", s.isClinicMed)
            put("isPrepaid", s.isPrepaid)
            put("medicationFee", s.medicationFee)
            put("sessionFee", s.sessionFee)
            put("invoiceId", s.invoiceId ?: "")
            put("notes", s.notes)

            val cArr = JSONArray()
            s.consumables.forEach { c ->
              val cObj = JSONObject().apply {
                put("id", c.id)
                put("medicineId", c.medicineId)
                put("name", c.name)
                put("quantity", c.quantity)
                put("unitPrice", c.unitPrice)
              }
              cArr.put(cObj)
            }
            put("consumables", cArr)
          }
          sArr.put(sObj)
        }
        put("sessions", sArr)
      }
      arr.put(obj)
    }
    getPrefs(context).edit().putString(KEY_TREATMENT_CARDS, arr.toString()).apply()
  }

  fun loadTreatmentCards(context: Context): List<TreatmentCard>? {
    val str = getPrefs(context).getString(KEY_TREATMENT_CARDS, null) ?: return null
    return try {
      val arr = JSONArray(str)
      val list = mutableListOf<TreatmentCard>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val sArr = o.optJSONArray("sessions")
        val sessions = mutableListOf<TreatmentSession>()
        if (sArr != null) {
          for (j in 0 until sArr.length()) {
            val so = sArr.getJSONObject(j)
            val cArr = so.optJSONArray("consumables")
            val consumables = mutableListOf<TreatmentConsumable>()
            if (cArr != null) {
              for (k in 0 until cArr.length()) {
                val co = cArr.getJSONObject(k)
                consumables.add(
                  TreatmentConsumable(
                    id = co.optString("id", UUID.randomUUID().toString()),
                    medicineId = co.optString("medicineId"),
                    name = co.optString("name"),
                    quantity = co.optInt("quantity", 1),
                    unitPrice = co.optDouble("unitPrice", 0.0)
                  )
                )
              }
            }
            val status = try {
              TreatmentStatus.valueOf(so.optString("status", "PENDING"))
            } catch (_: Exception) {
              TreatmentStatus.PENDING
            }
            sessions.add(
              TreatmentSession(
                id = so.optString("id", UUID.randomUUID().toString()),
                sessionNumber = so.optInt("sessionNumber", j + 1),
                scheduledDate = so.optString("scheduledDate"),
                scheduledTime = so.optString("scheduledTime", "08:00 AM"),
                administeredAt = so.optString("administeredAt").ifBlank { null },
                administeredBy = so.optString("administeredBy"),
                status = status,
                isClinicMed = so.optBoolean("isClinicMed", true),
                isPrepaid = so.optBoolean("isPrepaid", false),
                medicationFee = so.optDouble("medicationFee", 0.0),
                sessionFee = so.optDouble("sessionFee", 3000.0),
                consumables = consumables,
                invoiceId = so.optString("invoiceId").ifBlank { null },
                notes = so.optString("notes")
              )
            )
          }
        }
        val route = try {
          TreatmentRoute.valueOf(o.optString("route", "IM"))
        } catch (_: Exception) {
          TreatmentRoute.IM
        }
        val cardStatus = try {
          TreatmentStatus.valueOf(o.optString("cardStatus", "IN_PROGRESS"))
        } catch (_: Exception) {
          TreatmentStatus.IN_PROGRESS
        }
        val isCocktail = o.optBoolean("isCocktail", false)
        val ckArr = o.optJSONArray("cocktailItems")
        val cocktailItems = mutableListOf<CocktailDrugItem>()
        if (ckArr != null) {
          for (j in 0 until ckArr.length()) {
            val cko = ckArr.getJSONObject(j)
            cocktailItems.add(
              CocktailDrugItem(
                id = cko.optString("id", UUID.randomUUID().toString()),
                medicineId = cko.optString("medicineId"),
                name = cko.optString("name"),
                dosage = cko.optString("dosage"),
                quantity = cko.optInt("quantity", 1),
                unitPrice = cko.optDouble("unitPrice", 0.0)
              )
            )
          }
        }

        list.add(
          TreatmentCard(
            id = o.optString("id"),
            patientId = o.optString("patientId"),
            patientName = o.optString("patientName"),
            patientHn = o.optString("patientHn"),
            doctorName = o.optString("doctorName"),
            prescribedDate = o.optString("prescribedDate"),
            medicationId = o.optString("medicationId"),
            medicationName = o.optString("medicationName"),
            dosage = o.optString("dosage"),
            route = route,
            frequency = o.optString("frequency", "Stat"),
            totalDays = o.optInt("totalDays", 3),
            totalSessions = o.optInt("totalSessions", 6),
            sessions = sessions,
            instructions = o.optString("instructions"),
            sessionFee = o.optDouble("sessionFee", 3000.0),
            medicationFee = o.optDouble("medicationFee", 0.0),
            isBilledPerSession = o.optBoolean("isBilledPerSession", true),
            isPayPerVisit = o.optBoolean("isPayPerVisit", true),
            isPrepaidFullCourse = o.optBoolean("isPrepaidFullCourse", false),
            isCocktail = isCocktail,
            cocktailItems = cocktailItems,
            isPatientSupplied = o.optBoolean("isPatientSupplied", false),
            cardStatus = cardStatus,
            discontinueReason = o.optString("discontinueReason"),
            discontinuedBy = o.optString("discontinuedBy"),
            discontinuedAt = o.optString("discontinuedAt"),
            notes = o.optString("notes")
          )
        )
      }
      val deletedCardIds = loadDeletedTreatmentCardIds(context)
      list.filterNot { deletedCardIds.contains(it.id) }
    } catch (_: Exception) {
      null
    }
  }

  // 7. Expenses
  fun saveExpenses(context: Context, list: List<ExpenseRecord>) {
    val arr = JSONArray()
    list.forEach { e ->
      val obj = JSONObject().apply {
        put("id", e.id)
        put("voucherNo", e.voucherNo)
        put("date", e.date)
        put("category", e.category)
        put("title", e.title)
        put("amount", e.amount)
        put("payee", e.payee)
        put("paymentMethod", e.paymentMethod.name)
        put("recordedBy", e.recordedBy)
        put("notes", e.notes)
      }
      arr.put(obj)
    }
    getPrefs(context).edit().putString(KEY_EXPENSES, arr.toString()).apply()
  }

  fun loadExpenses(context: Context): List<ExpenseRecord>? {
    val str = getPrefs(context).getString(KEY_EXPENSES, null) ?: return null
    return try {
      val arr = JSONArray(str)
      val list = mutableListOf<ExpenseRecord>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        list.add(
          ExpenseRecord(
            id = o.optString("id", UUID.randomUUID().toString()),
            voucherNo = o.optString("voucherNo"),
            date = o.optString("date"),
            category = o.optString("category", "General"),
            title = o.optString("title"),
            amount = o.optDouble("amount", 0.0),
            payee = o.optString("payee"),
            paymentMethod = try { PaymentMethod.valueOf(o.optString("paymentMethod", "CASH")) } catch (_: Exception) { PaymentMethod.CASH },
            recordedBy = o.optString("recordedBy"),
            notes = o.optString("notes")
          )
        )
      }
      list
    } catch (_: Exception) {
      null
    }
  }

  // 8. Vaccines
  fun saveVaccines(context: Context, list: List<VaccineRecord>) {
    val arr = JSONArray()
    list.forEach { v ->
      val obj = JSONObject().apply {
        put("id", v.id)
        put("patientId", v.patientId)
        put("patientName", v.patientName)
        put("vaccineName", v.vaccineName)
        put("doseNumber", v.doseNumber)
        put("givenDate", v.givenDate.ifBlank { v.dateAdministered })
        put("nextDueDate", v.nextDueDate ?: "")
        put("batchNumber", v.batchNumber.ifBlank { v.batchLotNumber })
        put("givenBy", v.givenBy)
        put("remarks", v.remarks)
        put("regimeName", v.regimeName)
        put("isReminderSent", v.isReminderSent)
      }
      arr.put(obj)
    }
    getPrefs(context).edit().putString(KEY_VACCINES, arr.toString()).apply()
  }

  fun loadVaccines(context: Context): List<VaccineRecord>? {
    val str = getPrefs(context).getString(KEY_VACCINES, null) ?: return null
    return try {
      val arr = JSONArray(str)
      val list = mutableListOf<VaccineRecord>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        list.add(
          VaccineRecord(
            id = o.optString("id", UUID.randomUUID().toString()),
            patientId = o.optString("patientId"),
            patientName = o.optString("patientName", "Patient"),
            vaccineName = o.optString("vaccineName"),
            doseNumber = o.optString("doseNumber", "Dose 1"),
            givenDate = o.optString("givenDate").ifBlank { o.optString("dateAdministered") },
            nextDueDate = if (o.has("nextDueDate") && o.getString("nextDueDate").isNotBlank()) o.getString("nextDueDate") else null,
            batchNumber = o.optString("batchNumber").ifBlank { o.optString("batchLotNumber") },
            givenBy = o.optString("givenBy", "Nurse"),
            remarks = o.optString("remarks"),
            regimeName = o.optString("regimeName"),
            isReminderSent = o.optBoolean("isReminderSent", false)
          )
        )
      }
      list
    } catch (_: Exception) {
      null
    }
  }

  // 10.5 Suppliers
  fun saveSuppliers(context: Context, list: List<Supplier>) {
    val arr = JSONArray()
    list.forEach { s ->
      val obj = JSONObject().apply {
        put("id", s.id)
        put("name", s.name)
        put("contactPerson", s.contactPerson)
        put("phone", s.phone)
        put("address", s.address)
        put("email", s.email)
      }
      arr.put(obj)
    }
    getPrefs(context).edit().putString(KEY_SUPPLIERS, arr.toString()).apply()
  }

  fun loadSuppliers(context: Context): List<Supplier>? {
    val str = getPrefs(context).getString(KEY_SUPPLIERS, null) ?: return null
    return try {
      val arr = JSONArray(str)
      val list = mutableListOf<Supplier>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        list.add(
          Supplier(
            id = o.optString("id", UUID.randomUUID().toString()),
            name = o.optString("name"),
            contactPerson = o.optString("contactPerson"),
            phone = o.optString("phone"),
            address = o.optString("address", "Mandalay"),
            email = o.optString("email")
          )
        )
      }
      list
    } catch (_: Exception) {
      null
    }
  }

  // 10b. Master Procedures Persistence
  private const val KEY_PROCEDURE_CATEGORIES = "procedure_categories_list"

  fun saveProcedureCategories(context: Context, categories: List<String>) {
    val arr = JSONArray()
    categories.forEach { arr.put(it) }
    getPrefs(context).edit().putString(KEY_PROCEDURE_CATEGORIES, arr.toString()).apply()
  }

  fun loadProcedureCategories(context: Context): List<String>? {
    val str = getPrefs(context).getString(KEY_PROCEDURE_CATEGORIES, null) ?: return null
    return try {
      val arr = JSONArray(str)
      val list = mutableListOf<String>()
      for (i in 0 until arr.length()) {
        val s = arr.optString(i)
        if (s.isNotBlank()) list.add(s)
      }
      list
    } catch (_: Exception) {
      null
    }
  }

  fun saveProcedures(context: Context, list: List<ProcedureItem>) {
    val arr = JSONArray()
    list.forEach { p ->
      val obj = JSONObject().apply {
        put("id", p.id)
        put("code", p.code)
        put("name", p.name)
        put("myanmarName", p.myanmarName)
        put("category", p.category)
        put("price", p.price)
        put("standardFee", p.standardFee)
        put("consumableCost", p.consumableCost)
        put("notes", p.notes)
        put("dateTime", p.dateTime)
        val consArr = JSONArray()
        p.consumableItems.forEach { c ->
          consArr.put(JSONObject().apply {
            put("id", c.id)
            put("medicineId", c.medicineId)
            put("name", c.name)
            put("quantity", c.quantity)
            put("unitPrice", c.unitPrice)
            put("unitType", c.unitType)
          })
        }
        put("consumableItems", consArr)
      }
      arr.put(obj)
    }
    getPrefs(context).edit().putString(KEY_PROCEDURES, arr.toString()).apply()
  }

  fun loadProcedures(context: Context): List<ProcedureItem>? {
    val str = getPrefs(context).getString(KEY_PROCEDURES, null) ?: return null
    return try {
      val arr = JSONArray(str)
      val list = mutableListOf<ProcedureItem>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val consList = mutableListOf<ProcedureConsumable>()
        val consArr = o.optJSONArray("consumableItems")
        if (consArr != null) {
          for (j in 0 until consArr.length()) {
            val co = consArr.getJSONObject(j)
            consList.add(
              ProcedureConsumable(
                id = co.optString("id", UUID.randomUUID().toString()),
                medicineId = co.optString("medicineId"),
                name = co.optString("name"),
                quantity = co.optInt("quantity", 1),
                unitPrice = co.optDouble("unitPrice", 0.0),
                unitType = co.optString("unitType", "pcs")
              )
            )
          }
        }
        list.add(
          ProcedureItem(
            id = o.optString("id", UUID.randomUUID().toString()),
            code = o.optString("code"),
            name = o.optString("name"),
            myanmarName = o.optString("myanmarName", o.optString("name")),
            category = o.optString("category", "Minor Surgery"),
            price = o.optDouble("price", 0.0),
            standardFee = o.optDouble("standardFee", o.optDouble("price", 0.0)),
            consumableCost = o.optDouble("consumableCost", 0.0),
            notes = o.optString("notes"),
            dateTime = o.optString("dateTime"),
            consumableItems = consList
          )
        )
      }
      list
    } catch (_: Exception) {
      null
    }
  }

  // 11. Clinic Settings & Default Fee Configuration
  fun settingsToJson(s: ClinicSettings): JSONObject {
    return JSONObject().apply {
      put("clinicNameEn", s.clinicNameEn)
      put("clinicNameMm", s.clinicNameMm)
      put("clinicSubtitleMm", s.clinicSubtitleMm)
      put("addressMm", s.addressMm)
      put("clinicAddress", s.clinicAddress)
      put("phonePrimary", s.phonePrimary)
      put("phoneSecondary", s.phoneSecondary)
      put("clinicPhone", s.clinicPhone)
      put("clinicHours", s.clinicHours)
      put("clinicRegNo", s.clinicRegNo)
      put("doctorName", s.doctorName)
      put("doctorDegree", s.doctorDegree)
      put("doctorSama", s.doctorSama)
      put("defaultPathologistName", s.defaultPathologistName)
      put("defaultPathologistDegree", s.defaultPathologistDegree)
      put("defaultPathologistSama", s.defaultPathologistSama)
      put("defaultPathologistTitle", s.defaultPathologistTitle)
      put("defaultConsultationFee", s.defaultConsultationFee)
      put("defaultImInjectionFee", s.defaultImInjectionFee)
      put("defaultIvPushFee", s.defaultIvPushFee)
      put("defaultIvInfusionFee", s.defaultIvInfusionFee)
      put("defaultNebulizerFee", s.defaultNebulizerFee)
      put("defaultDepoFee", s.defaultDepoFee)
      put("defaultDocumentationFee", s.defaultDocumentationFee)
      put("allowQuickLogin", s.allowQuickLogin)
      put("thermalPaperWidthMm", s.thermalPaperWidthMm)
      put("receiptGreetingMm", s.receiptGreetingMm)
      put("clinicLogoUri", s.clinicLogoUri)
      put("clinicLogoBase64", s.clinicLogoBase64)
      put("bluetoothPrinterMac", s.bluetoothPrinterMac)
      put("preferredThermalPrinterAddress", s.preferredThermalPrinterAddress)
      put("wifiHubHostIp", s.wifiHubHostIp)
      put("wifiSyncPort", s.wifiSyncPort)
      put("supabaseUrl", s.supabaseUrl)
      put("supabaseAnonKey", s.supabaseAnonKey)
      put("enableSupabaseSync", s.enableSupabaseSync)
      put("activeStationName", s.activeStationName)
      put("updatedAt", if (s.updatedAt > 0L) s.updatedAt else System.currentTimeMillis())
    }
  }

  fun ensureLocalLogoFile(context: Context, logoBase64: String, existingUri: String): String {
    val defaultFile = java.io.File(context.filesDir, "clinic_logo.png")
    if (logoBase64.isNotBlank()) {
      try {
        val clean = if (logoBase64.contains(",")) logoBase64.substringAfter(",") else logoBase64
        val bytes = android.util.Base64.decode(clean, android.util.Base64.DEFAULT)
        defaultFile.writeBytes(bytes)
        return defaultFile.absolutePath
      } catch (_: Exception) {}
    }
    if (existingUri.isNotBlank()) {
      val f = java.io.File(existingUri)
      if (f.exists() && f.length() > 0) return existingUri
    }
    if (defaultFile.exists() && defaultFile.length() > 0) {
      return defaultFile.absolutePath
    }
    return ""
  }

  fun settingsFromJson(o: JSONObject, fallback: ClinicSettings = ClinicSettings()): ClinicSettings {
    val addr = o.optString("clinicAddress", o.optString("addressMm", fallback.addressMm))
    val phone1 = o.optString("phonePrimary", o.optString("clinicPhone", fallback.phonePrimary))
    val phoneCombined = o.optString("clinicPhone", phone1)
    return ClinicSettings(
      clinicNameEn = o.optString("clinicNameEn", fallback.clinicNameEn),
      clinicNameMm = o.optString("clinicNameMm", fallback.clinicNameMm),
      clinicSubtitleMm = o.optString("clinicSubtitleMm", fallback.clinicSubtitleMm),
      addressMm = addr,
      clinicAddress = addr,
      phonePrimary = phone1,
      phoneSecondary = o.optString("phoneSecondary", fallback.phoneSecondary),
      clinicPhone = phoneCombined,
      clinicHours = o.optString("clinicHours", fallback.clinicHours),
      clinicRegNo = o.optString("clinicRegNo", fallback.clinicRegNo),
      doctorName = o.optString("doctorName", fallback.doctorName),
      doctorDegree = o.optString("doctorDegree", fallback.doctorDegree),
      doctorSama = o.optString("doctorSama", fallback.doctorSama),
      defaultPathologistName = o.optString("defaultPathologistName", fallback.defaultPathologistName).ifBlank { fallback.doctorName },
      defaultPathologistDegree = o.optString("defaultPathologistDegree", fallback.defaultPathologistDegree).ifBlank { fallback.doctorDegree },
      defaultPathologistSama = o.optString("defaultPathologistSama", fallback.defaultPathologistSama).ifBlank { fallback.doctorSama },
      defaultPathologistTitle = o.optString("defaultPathologistTitle", fallback.defaultPathologistTitle).ifBlank { "Consultant Pathologist" },
      defaultConsultationFee = if (o.has("defaultConsultationFee")) o.optDouble("defaultConsultationFee", fallback.defaultConsultationFee) else fallback.defaultConsultationFee,
      defaultImInjectionFee = if (o.has("defaultImInjectionFee")) o.optDouble("defaultImInjectionFee", fallback.defaultImInjectionFee) else fallback.defaultImInjectionFee,
      defaultIvPushFee = if (o.has("defaultIvPushFee")) o.optDouble("defaultIvPushFee", fallback.defaultIvPushFee) else fallback.defaultIvPushFee,
      defaultIvInfusionFee = if (o.has("defaultIvInfusionFee")) o.optDouble("defaultIvInfusionFee", fallback.defaultIvInfusionFee) else fallback.defaultIvInfusionFee,
      defaultNebulizerFee = if (o.has("defaultNebulizerFee")) o.optDouble("defaultNebulizerFee", fallback.defaultNebulizerFee) else fallback.defaultNebulizerFee,
      defaultDepoFee = if (o.has("defaultDepoFee")) o.optDouble("defaultDepoFee", fallback.defaultDepoFee) else fallback.defaultDepoFee,
      defaultDocumentationFee = if (o.has("defaultDocumentationFee")) o.optDouble("defaultDocumentationFee", fallback.defaultDocumentationFee) else fallback.defaultDocumentationFee,
      allowQuickLogin = o.optBoolean("allowQuickLogin", fallback.allowQuickLogin),
      thermalPaperWidthMm = if (o.has("thermalPaperWidthMm")) o.optInt("thermalPaperWidthMm", fallback.thermalPaperWidthMm) else fallback.thermalPaperWidthMm,
      receiptGreetingMm = o.optString("receiptGreetingMm", fallback.receiptGreetingMm),
      clinicLogoUri = o.optString("clinicLogoUri", fallback.clinicLogoUri),
      clinicLogoBase64 = o.optString("clinicLogoBase64", fallback.clinicLogoBase64),
      bluetoothPrinterMac = o.optString("bluetoothPrinterMac", fallback.bluetoothPrinterMac),
      preferredThermalPrinterAddress = o.optString("preferredThermalPrinterAddress", fallback.preferredThermalPrinterAddress),
      wifiHubHostIp = o.optString("wifiHubHostIp", fallback.wifiHubHostIp),
      wifiSyncPort = if (o.has("wifiSyncPort")) o.optInt("wifiSyncPort", fallback.wifiSyncPort) else fallback.wifiSyncPort,
      supabaseUrl = o.optString("supabaseUrl", fallback.supabaseUrl),
      supabaseAnonKey = o.optString("supabaseAnonKey", fallback.supabaseAnonKey),
      enableSupabaseSync = o.optBoolean("enableSupabaseSync", fallback.enableSupabaseSync),
      activeStationName = o.optString("activeStationName", fallback.activeStationName),
      updatedAt = o.optLong("updatedAt", fallback.updatedAt)
    )
  }
  fun saveClinicSettings(context: Context, s: ClinicSettings) {
    val cleanLogoUri = ensureLocalLogoFile(context, s.clinicLogoBase64, s.clinicLogoUri)
    val defaultFile = java.io.File(context.filesDir, "clinic_logo.png")
    val effectiveBase64 = if (s.clinicLogoBase64.isNotBlank()) {
      if (s.clinicLogoBase64.length > 250_000) "" else s.clinicLogoBase64
    } else if (defaultFile.exists() && defaultFile.length() in 1..180_000) {
      try {
        android.util.Base64.encodeToString(defaultFile.readBytes(), android.util.Base64.NO_WRAP)
      } catch (_: Exception) { "" }
    } else {
      ""
    }
    val effectiveS = s.copy(
      clinicLogoUri = cleanLogoUri,
      clinicLogoBase64 = effectiveBase64
    )
    val obj = settingsToJson(effectiveS)
    getPrefs(context).edit().putString(KEY_CLINIC_SETTINGS, obj.toString()).apply()
  }

  fun loadClinicSettings(context: Context): ClinicSettings {
    val str = getPrefs(context).getString(KEY_CLINIC_SETTINGS, null) ?: return ClinicSettings()
    return try {
      val parsed = settingsFromJson(JSONObject(str))
      val logoFile = java.io.File(context.filesDir, "clinic_logo.png")
      val hasFile = logoFile.exists() && logoFile.length() > 0
      val resolvedUri = if (hasFile && (parsed.clinicLogoUri.isBlank() || !java.io.File(parsed.clinicLogoUri).exists())) {
        logoFile.absolutePath
      } else parsed.clinicLogoUri

      val resolvedBase64 = if (parsed.clinicLogoBase64.isBlank() && hasFile && logoFile.length() <= 180_000) {
        try {
          android.util.Base64.encodeToString(logoFile.readBytes(), android.util.Base64.NO_WRAP)
        } catch (_: Exception) { "" }
      } else parsed.clinicLogoBase64

      parsed.copy(clinicLogoUri = resolvedUri, clinicLogoBase64 = resolvedBase64)
    } catch (_: Exception) {
      ClinicSettings()
    }
  }

  fun generateExpensesCsv(expenses: List<ExpenseRecord>): String {
    val sb = StringBuilder()
    sb.append("VoucherNo,Date,Category,Title,Amount,Payee,PaymentMethod,RecordedBy,Notes\n")
    for (e in expenses) {
      val vNo = e.voucherNo.replace(",", " ")
      val d = e.date.replace(",", " ")
      val cat = e.category.replace(",", " ")
      val title = e.title.replace(",", " ")
      val amt = e.amount
      val payee = e.payee.replace(",", " ")
      val pm = e.paymentMethod.name
      val rec = e.recordedBy.replace(",", " ")
      val notes = e.notes.replace(",", " ")
      sb.append("$vNo,$d,$cat,$title,$amt,$payee,$pm,$rec,$notes\n")
    }
    return sb.toString()
  }

  fun generatePatientsCsv(patients: List<Patient>): String {
    val sb = StringBuilder()
    sb.append("TokenNo,HN,Name,Age,Gender,Phone,Address,Status,BP,Pulse,Temp,SPO2,Weight,RBS,Allergies,Notes\n")
    for (p in patients) {
      val name = p.name.replace(",", " ")
      val hn = p.hn.replace(",", " ")
      val phone = p.phone.replace(",", " ")
      val addr = p.address.replace(",", " ")
      val bp = p.vitals.bloodPressure.replace(",", " ")
      val allergies = p.knownAllergies.joinToString("; ").replace(",", " ")
      val notes = p.notes.replace(",", " ")
      sb.append("${p.tokenNumber},$hn,$name,${p.age},${p.gender.name},$phone,$addr,${p.status.name},$bp,${p.vitals.pulseRate},${p.vitals.temperatureCelsius},${p.vitals.oxygenSaturation},${p.vitals.weightKg},${p.vitals.rbs},$allergies,$notes\n")
    }
    return sb.toString()
  }

  fun generateInventoryCsv(medicines: List<Medicine>): String {
    val sb = StringBuilder()
    sb.append("Name,GenericName,DosageForm,Category,UnitType,TotalStock,MinThreshold,CostPrice,SellingPrice,Supplier\n")
    for (m in medicines) {
      val name = m.name.replace(",", " ")
      val generic = m.genericName.replace(",", " ")
      val form = m.dosageForm.replace(",", " ")
      val cat = m.category.replace(",", " ")
      val unit = m.unitType.replace(",", " ")
      val sup = m.primarySupplier.replace(",", " ")
      sb.append("$name,$generic,$form,$cat,$unit,${m.totalStock},${m.minStockThreshold},${m.effectiveCostPrice},${m.sellingPrice},$sup\n")
    }
    return sb.toString()
  }

  fun generateConsultationsCsv(consultations: List<ConsultationRecord>): String {
    val sb = StringBuilder()
    sb.append("ID,PatientName,DoctorName,Diagnoses,Subjective,Objective,Assessment,Plan,ConsultationFee,FollowUp\n")
    for (c in consultations) {
      val pat = c.patientName.replace(",", " ")
      val doc = c.doctorName.replace(",", " ")
      val diag = c.diagnosisList.joinToString("; ").replace(",", " ")
      val s = c.subjective.replace(",", " ")
      val o = c.objective.replace(",", " ")
      val a = c.assessment.replace(",", " ")
      val p = c.plan.replace(",", " ")
      val fu = c.followUpAppointment.replace(",", " ")
      sb.append("${c.id},$pat,$doc,$diag,$s,$o,$a,$p,${c.consultationFee},$fu\n")
    }
    return sb.toString()
  }

  fun generateInvoicesCsv(invoices: List<Invoice>): String {
    val sb = StringBuilder()
    sb.append("InvoiceNo,PatientName,TotalAmount,PaidAmount,ChangeAmount,PaymentMethod,PaymentStatus,Cashier,Date\n")
    for (inv in invoices) {
      val invNo = inv.invoiceNumber.replace(",", " ")
      val pat = inv.patientName.replace(",", " ")
      val cashier = inv.cashierName.replace(",", " ")
      val date = inv.timestamp.replace(",", " ")
      sb.append("$invNo,$pat,${inv.totalAmount},${inv.paidAmount},${inv.changeAmount},${inv.paymentMethod.name},${inv.paymentStatus},$cashier,$date\n")
    }
    return sb.toString()
  }

  fun generateFullBackupJson(
    context: Context,
    patients: List<Patient> = loadPatients(context) ?: emptyList(),
    medicines: List<Medicine> = loadMedicines(context) ?: emptyList(),
    consultations: List<ConsultationRecord> = loadConsultations(context) ?: emptyList(),
    invoices: List<Invoice> = loadInvoices(context) ?: emptyList(),
    vaccines: List<VaccineRecord> = emptyList()
  ): String {
    val root = JSONObject()
    root.put("exportTime", java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date()))
    root.put("patientCount", patients.size)
    root.put("medicineCount", medicines.size)
    root.put("consultationCount", consultations.size)
    root.put("invoiceCount", invoices.size)

    val patArr = JSONArray()
    patients.forEach { p ->
      val po = JSONObject()
      po.put("id", p.id)
      po.put("tokenNumber", p.tokenNumber)
      po.put("name", p.name)
      po.put("age", p.age)
      po.put("gender", p.gender.name)
      po.put("phone", p.phone)
      po.put("address", p.address)
      po.put("status", p.status.name)
      po.put("notes", p.notes)
      patArr.put(po)
    }
    root.put("patients", patArr)

    val medArr = JSONArray()
    medicines.forEach { m ->
      val mo = JSONObject()
      mo.put("id", m.id)
      mo.put("name", m.name)
      mo.put("genericName", m.genericName)
      mo.put("category", m.category)
      medArr.put(mo)
    }
    root.put("medicines", medArr)

    val invArr = JSONArray()
    invoices.forEach { inv ->
      val io = JSONObject()
      io.put("id", inv.id)
      io.put("invoiceNumber", inv.invoiceNumber)
      io.put("patientName", inv.patientName)
      io.put("totalAmount", inv.totalAmount)
      invArr.put(io)
    }
    root.put("invoices", invArr)

    return root.toString(2)
  }

  fun saveKnownPeerIps(context: Context, ips: Set<String>) {
    val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    prefs.edit().putStringSet("known_peer_ips", ips).apply()
  }

  fun loadKnownPeerIps(context: Context): Set<String> {
    val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    return prefs.getStringSet("known_peer_ips", emptySet()) ?: emptySet()
  }

  // 17. Lab Templates
  fun saveLabTemplates(context: Context, templates: List<LabTestTemplate>) {
    val arr = JSONArray()
    templates.forEach { tmpl ->
      val to = JSONObject()
      to.put("id", tmpl.id)
      to.put("name", tmpl.name)
      to.put("category", tmpl.category)
      to.put("defaultPrice", tmpl.defaultPrice)
      to.put("specimenType", tmpl.specimenType)
      to.put("isAnalyzerSlipOnly", tmpl.isAnalyzerSlipOnly)
      to.put("updatedAt", tmpl.updatedAt)
      val pArr = JSONArray()
      tmpl.parameters.forEach { p ->
        val po = JSONObject()
        po.put("name", p.name)
        po.put("result", p.result)
        po.put("unit", p.unit)
        po.put("referenceRange", p.referenceRange)
        po.put("flag", p.flag)
        po.put("section", p.section)
        pArr.put(po)
      }
      to.put("parameters", pArr)
      arr.put(to)
    }
    getPrefs(context).edit().putString(KEY_LAB_TEMPLATES, arr.toString()).apply()
  }

  fun loadLabTemplates(context: Context): List<LabTestTemplate>? {
    val str = getPrefs(context).getString(KEY_LAB_TEMPLATES, null) ?: return null
    return try {
      val arr = JSONArray(str)
      val list = mutableListOf<LabTestTemplate>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val pArr = o.optJSONArray("parameters")
        val params = mutableListOf<LabTestParameter>()
        if (pArr != null) {
          for (j in 0 until pArr.length()) {
            val po = pArr.getJSONObject(j)
            params.add(
              LabTestParameter(
                name = po.optString("name"),
                result = po.optString("result"),
                unit = po.optString("unit"),
                referenceRange = po.optString("referenceRange"),
                flag = po.optString("flag"),
                section = po.optString("section", "")
              )
            )
          }
        }
        list.add(
          LabTestTemplate(
            id = o.optString("id", UUID.randomUUID().toString()),
            name = o.optString("name"),
            category = o.optString("category", "Hematology"),
            defaultPrice = o.optDouble("defaultPrice", 0.0),
            specimenType = o.optString("specimenType", "Blood"),
            isAnalyzerSlipOnly = o.optBoolean("isAnalyzerSlipOnly", false),
            parameters = params,
            updatedAt = o.optLong("updatedAt", 0L)
          )
        )
      }
      list
    } catch (_: Exception) {
      null
    }
  }

  // 18. Lab Orders
  fun saveLabOrders(context: Context, orders: List<LabOrder>) {
    val arr = JSONArray()
    orders.forEach { ord ->
      val oo = JSONObject()
      oo.put("id", ord.id)
      oo.put("orderNumber", ord.orderNumber)
      oo.put("patientId", ord.patientId)
      oo.put("patientName", ord.patientName)
      oo.put("patientHn", ord.patientHn)
      oo.put("patientPhone", ord.patientPhone)
      oo.put("patientAddress", ord.patientAddress)
      oo.put("patientAge", ord.patientAge)
      oo.put("patientGender", ord.patientGender.name)
      oo.put("doctorName", ord.doctorName)
      oo.put("orderDate", ord.orderDate)
      oo.put("orderTime", ord.orderTime)
      oo.put("status", ord.status.name)
      oo.put("totalAmount", ord.totalAmount)
      oo.put("paidAmount", ord.paidAmount)
      oo.put("paymentStatus", ord.paymentStatus)
      oo.put("invoiceNumber", ord.invoiceNumber)
      oo.put("technicianName", ord.technicianName)
      oo.put("completedAt", ord.completedAt)
      oo.put("notes", ord.notes)
      oo.put("pathologistName", ord.pathologistName)
      oo.put("pathologistDegree", ord.pathologistDegree)
      oo.put("pathologistSama", ord.pathologistSama)
      oo.put("pathologistTitle", ord.pathologistTitle)
      oo.put("showDoctorSeal", ord.showDoctorSeal)
      oo.put("showTechnicianSign", ord.showTechnicianSign)
      oo.put("updatedAt", ord.updatedAt)

      val iArr = JSONArray()
      ord.items.forEach { item ->
        val io = JSONObject()
        io.put("testId", item.testId)
        io.put("testName", item.testName)
        io.put("category", item.category)
        io.put("price", item.price)
        io.put("specimenType", item.specimenType)
        io.put("remarks", item.remarks)
        io.put("attachedImageUri", item.attachedImageUri ?: "")
        io.put("isCompleted", item.isCompleted)
        io.put("preferSlipPrint", item.preferSlipPrint)

        val pArr = JSONArray()
        item.parameters.forEach { p ->
          val po = JSONObject()
          po.put("name", p.name)
          po.put("result", p.result)
          po.put("unit", p.unit)
          po.put("referenceRange", p.referenceRange)
          po.put("flag", p.flag)
          po.put("section", p.section)
          pArr.put(po)
        }
        io.put("parameters", pArr)
        iArr.put(io)
      }
      oo.put("items", iArr)
      arr.put(oo)
    }
    getPrefs(context).edit().putString(KEY_LAB_ORDERS, arr.toString()).apply()
  }

  fun loadLabOrders(context: Context): List<LabOrder>? {
    val str = getPrefs(context).getString(KEY_LAB_ORDERS, null) ?: return null
    return try {
      val arr = JSONArray(str)
      val list = mutableListOf<LabOrder>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val iArr = o.optJSONArray("items")
        val items = mutableListOf<LabOrderItem>()
        if (iArr != null) {
          for (j in 0 until iArr.length()) {
            val io = iArr.getJSONObject(j)
            val pArr = io.optJSONArray("parameters")
            val params = mutableListOf<LabTestParameter>()
            if (pArr != null) {
              for (k in 0 until pArr.length()) {
                val po = pArr.getJSONObject(k)
                params.add(
                  LabTestParameter(
                    name = po.optString("name"),
                    result = po.optString("result"),
                    unit = po.optString("unit"),
                    referenceRange = po.optString("referenceRange"),
                    flag = po.optString("flag"),
                    section = po.optString("section", "")
                  )
                )
              }
            }
            items.add(
              LabOrderItem(
                testId = io.optString("testId", UUID.randomUUID().toString()),
                testName = io.optString("testName"),
                category = io.optString("category", "General"),
                price = io.optDouble("price", 0.0),
                specimenType = io.optString("specimenType", "Blood"),
                remarks = io.optString("remarks"),
                attachedImageUri = io.optString("attachedImageUri").ifBlank { null },
                isCompleted = io.optBoolean("isCompleted", false),
                preferSlipPrint = io.optBoolean("preferSlipPrint", false),
                parameters = params
              )
            )
          }
        }
        val gender = try {
          Gender.valueOf(o.optString("patientGender", "MALE"))
        } catch (_: Exception) {
          Gender.MALE
        }
        val status = try {
          LabOrderStatus.valueOf(o.optString("status", "ORDERED"))
        } catch (_: Exception) {
          LabOrderStatus.ORDERED
        }
        list.add(
          LabOrder(
            id = o.optString("id", UUID.randomUUID().toString()),
            orderNumber = o.optString("orderNumber"),
            patientId = o.optString("patientId"),
            patientName = o.optString("patientName"),
            patientHn = o.optString("patientHn"),
            patientPhone = o.optString("patientPhone"),
            patientAddress = o.optString("patientAddress"),
            patientAge = o.optInt("patientAge", 0),
            patientGender = gender,
            doctorName = o.optString("doctorName"),
            orderDate = o.optString("orderDate"),
            orderTime = o.optString("orderTime"),
            status = status,
            totalAmount = o.optDouble("totalAmount", 0.0),
            paidAmount = o.optDouble("paidAmount", 0.0),
            paymentStatus = o.optString("paymentStatus", "Unpaid"),
            invoiceNumber = o.optString("invoiceNumber"),
            technicianName = o.optString("technicianName"),
            completedAt = o.optString("completedAt"),
            notes = o.optString("notes"),
            pathologistName = o.optString("pathologistName", ""),
            pathologistDegree = o.optString("pathologistDegree", ""),
            pathologistSama = o.optString("pathologistSama", ""),
            pathologistTitle = o.optString("pathologistTitle", "Consultant Pathologist"),
            showDoctorSeal = o.optBoolean("showDoctorSeal", true),
            showTechnicianSign = o.optBoolean("showTechnicianSign", false),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            items = items
          )
        )
      }
      list
    } catch (_: Exception) {
      null
    }
  }

  // 19. Lab Invoices
  fun saveLabInvoices(context: Context, invoices: List<LabInvoice>) {
    val arr = JSONArray()
    invoices.forEach { inv ->
      val io = JSONObject()
      io.put("id", inv.id)
      io.put("invoiceNumber", inv.invoiceNumber)
      io.put("orderId", inv.orderId)
      io.put("patientId", inv.patientId)
      io.put("patientName", inv.patientName)
      io.put("patientHn", inv.patientHn)
      io.put("patientPhone", inv.patientPhone)
      io.put("patientAddress", inv.patientAddress)
      io.put("referringDoctorName", inv.referringDoctorName)
      io.put("totalAmount", inv.totalAmount)
      io.put("discount", inv.discount)
      io.put("netTotal", if (inv.netTotal > 0.0) inv.netTotal else (inv.totalAmount - inv.discount).coerceAtLeast(0.0))
      io.put("paidAmount", inv.paidAmount)
      io.put("changeAmount", inv.changeAmount)
      io.put("paymentMethod", inv.paymentMethod.name)
      io.put("cashierName", inv.cashierName)
      io.put("timestamp", inv.timestamp)

      val iArr = JSONArray()
      inv.items.forEach { item ->
        val itemObj = JSONObject()
        itemObj.put("testId", item.testId)
        itemObj.put("testName", item.testName)
        itemObj.put("category", item.category)
        itemObj.put("price", item.price)
        itemObj.put("specimenType", item.specimenType)
        itemObj.put("remarks", item.remarks)
        iArr.put(itemObj)
      }
      io.put("items", iArr)
      arr.put(io)
    }
    getPrefs(context).edit().putString(KEY_LAB_INVOICES, arr.toString()).apply()
  }

  fun loadLabInvoices(context: Context): List<LabInvoice>? {
    val str = getPrefs(context).getString(KEY_LAB_INVOICES, null) ?: return null
    return try {
      val arr = JSONArray(str)
      val list = mutableListOf<LabInvoice>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val pm = try {
          PaymentMethod.valueOf(o.optString("paymentMethod", "CASH"))
        } catch (_: Exception) {
          PaymentMethod.CASH
        }
        val totalAmt = o.optDouble("totalAmount", 0.0)
        val disc = o.optDouble("discount", 0.0)
        val defaultNet = (totalAmt - disc).coerceAtLeast(0.0)
        val net = o.optDouble("netTotal", defaultNet)
        val paid = o.optDouble("paidAmount", 0.0)
        val change = o.optDouble("changeAmount", 0.0)

        val itemsArr = o.optJSONArray("items")
        val itemsList = mutableListOf<LabOrderItem>()
        if (itemsArr != null) {
          for (j in 0 until itemsArr.length()) {
            val itemObj = itemsArr.getJSONObject(j)
            itemsList.add(
              LabOrderItem(
                testId = itemObj.optString("testId"),
                testName = itemObj.optString("testName"),
                category = itemObj.optString("category"),
                price = itemObj.optDouble("price", 0.0),
                specimenType = itemObj.optString("specimenType"),
                remarks = itemObj.optString("remarks")
              )
            )
          }
        }

        list.add(
          LabInvoice(
            id = o.optString("id", UUID.randomUUID().toString()),
            invoiceNumber = o.optString("invoiceNumber"),
            orderId = o.optString("orderId"),
            patientId = o.optString("patientId"),
            patientName = o.optString("patientName"),
            patientHn = o.optString("patientHn"),
            patientPhone = o.optString("patientPhone"),
            patientAddress = o.optString("patientAddress"),
            referringDoctorName = o.optString("referringDoctorName"),
            totalAmount = totalAmt,
            discount = disc,
            netTotal = if (net > 0.0) net else defaultNet,
            paidAmount = paid,
            changeAmount = change,
            paymentMethod = pm,
            cashierName = o.optString("cashierName", "Cashier"),
            timestamp = o.optString("timestamp"),
            items = itemsList
          )
        )
      }
      list
    } catch (_: Exception) {
      null
    }
  }

  fun getLabTemplatesJson(context: Context): String? {
    return getPrefs(context).getString(KEY_LAB_TEMPLATES, null)
  }

  fun getLabOrdersJson(context: Context): String? {
    return getPrefs(context).getString(KEY_LAB_ORDERS, null)
  }

  fun getLabInvoicesJson(context: Context): String? {
    return getPrefs(context).getString(KEY_LAB_INVOICES, null)
  }

  fun parseLabTemplates(jsonString: String): List<LabTestTemplate> {
    return try {
      val arr = JSONArray(jsonString)
      val list = mutableListOf<LabTestTemplate>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val pArr = o.optJSONArray("parameters")
        val params = mutableListOf<LabTestParameter>()
        if (pArr != null) {
          for (j in 0 until pArr.length()) {
            val po = pArr.getJSONObject(j)
            params.add(
              LabTestParameter(
                name = po.optString("name"),
                result = po.optString("result"),
                unit = po.optString("unit"),
                referenceRange = po.optString("referenceRange"),
                flag = po.optString("flag"),
                section = po.optString("section", "")
              )
            )
          }
        }
        list.add(
          LabTestTemplate(
            id = o.optString("id", UUID.randomUUID().toString()),
            name = o.optString("name"),
            category = o.optString("category", "Hematology"),
            defaultPrice = o.optDouble("defaultPrice", 0.0),
            specimenType = o.optString("specimenType", "Blood"),
            isAnalyzerSlipOnly = o.optBoolean("isAnalyzerSlipOnly", false),
            parameters = params,
            updatedAt = o.optLong("updatedAt", 0L)
          )
        )
      }
      list
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun parseLabOrders(jsonString: String): List<LabOrder> {
    return try {
      val arr = JSONArray(jsonString)
      val list = mutableListOf<LabOrder>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val iArr = o.optJSONArray("items")
        val items = mutableListOf<LabOrderItem>()
        if (iArr != null) {
          for (j in 0 until iArr.length()) {
            val io = iArr.getJSONObject(j)
            val pArr = io.optJSONArray("parameters")
            val params = mutableListOf<LabTestParameter>()
            if (pArr != null) {
              for (k in 0 until pArr.length()) {
                val po = pArr.getJSONObject(k)
                params.add(
                  LabTestParameter(
                    name = po.optString("name"),
                    result = po.optString("result"),
                    unit = po.optString("unit"),
                    referenceRange = po.optString("referenceRange"),
                    flag = po.optString("flag"),
                    section = po.optString("section", "")
                  )
                )
              }
            }
            items.add(
              LabOrderItem(
                testId = io.optString("testId", UUID.randomUUID().toString()),
                testName = io.optString("testName"),
                category = io.optString("category", "General"),
                price = io.optDouble("price", 0.0),
                specimenType = io.optString("specimenType", "Blood"),
                remarks = io.optString("remarks"),
                attachedImageUri = io.optString("attachedImageUri").ifBlank { null },
                isCompleted = io.optBoolean("isCompleted", false),
                preferSlipPrint = io.optBoolean("preferSlipPrint", false),
                parameters = params
              )
            )
          }
        }
        val gender = try {
          Gender.valueOf(o.optString("patientGender", "MALE"))
        } catch (_: Exception) {
          Gender.MALE
        }
        val status = try {
          LabOrderStatus.valueOf(o.optString("status", "ORDERED"))
        } catch (_: Exception) {
          LabOrderStatus.ORDERED
        }
        list.add(
          LabOrder(
            id = o.optString("id", UUID.randomUUID().toString()),
            orderNumber = o.optString("orderNumber"),
            patientId = o.optString("patientId"),
            patientName = o.optString("patientName"),
            patientHn = o.optString("patientHn"),
            patientPhone = o.optString("patientPhone"),
            patientAddress = o.optString("patientAddress"),
            patientAge = o.optInt("patientAge", 0),
            patientGender = gender,
            doctorName = o.optString("doctorName"),
            orderDate = o.optString("orderDate"),
            orderTime = o.optString("orderTime"),
            status = status,
            totalAmount = o.optDouble("totalAmount", 0.0),
            paidAmount = o.optDouble("paidAmount", 0.0),
            paymentStatus = o.optString("paymentStatus", "Unpaid"),
            invoiceNumber = o.optString("invoiceNumber"),
            technicianName = o.optString("technicianName"),
            completedAt = o.optString("completedAt"),
            notes = o.optString("notes"),
            pathologistName = o.optString("pathologistName", ""),
            pathologistDegree = o.optString("pathologistDegree", ""),
            pathologistSama = o.optString("pathologistSama", ""),
            pathologistTitle = o.optString("pathologistTitle", "Consultant Pathologist"),
            showDoctorSeal = o.optBoolean("showDoctorSeal", true),
            showTechnicianSign = o.optBoolean("showTechnicianSign", false),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            items = items
          )
        )
      }
      list
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun parseLabInvoices(jsonString: String): List<LabInvoice> {
    return try {
      val arr = JSONArray(jsonString)
      val list = mutableListOf<LabInvoice>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val pm = try {
          PaymentMethod.valueOf(o.optString("paymentMethod", "CASH"))
        } catch (_: Exception) {
          PaymentMethod.CASH
        }
        val totalAmt = o.optDouble("totalAmount", 0.0)
        val disc = o.optDouble("discount", 0.0)
        val defaultNet = (totalAmt - disc).coerceAtLeast(0.0)
        val net = o.optDouble("netTotal", defaultNet)
        val paid = o.optDouble("paidAmount", 0.0)
        val change = o.optDouble("changeAmount", 0.0)

        val itemsArr = o.optJSONArray("items")
        val itemsList = mutableListOf<LabOrderItem>()
        if (itemsArr != null) {
          for (j in 0 until itemsArr.length()) {
            val itemObj = itemsArr.getJSONObject(j)
            itemsList.add(
              LabOrderItem(
                testId = itemObj.optString("testId"),
                testName = itemObj.optString("testName"),
                category = itemObj.optString("category"),
                price = itemObj.optDouble("price", 0.0),
                specimenType = itemObj.optString("specimenType"),
                remarks = itemObj.optString("remarks")
              )
            )
          }
        }

        list.add(
          LabInvoice(
            id = o.optString("id", UUID.randomUUID().toString()),
            invoiceNumber = o.optString("invoiceNumber"),
            orderId = o.optString("orderId"),
            patientId = o.optString("patientId"),
            patientName = o.optString("patientName"),
            patientHn = o.optString("patientHn"),
            patientPhone = o.optString("patientPhone"),
            patientAddress = o.optString("patientAddress"),
            referringDoctorName = o.optString("referringDoctorName"),
            totalAmount = totalAmt,
            discount = disc,
            netTotal = if (net > 0.0) net else defaultNet,
            paidAmount = paid,
            changeAmount = change,
            paymentMethod = pm,
            cashierName = o.optString("cashierName", "Cashier"),
            timestamp = o.optString("timestamp"),
            items = itemsList
          )
        )
      }
      list
    } catch (_: Exception) {
      emptyList()
    }
  }

  // 12. Audit & Activity Logs Persistence
  fun saveAuditLogs(context: Context, logs: List<AuditLogEntry>) {
    val arr = JSONArray()
    // Cap at most recent 2000 entries to prevent memory bloat
    logs.take(2000).forEach { log ->
      val obj = JSONObject().apply {
        put("id", log.id)
        put("timestamp", log.timestamp)
        put("operatorName", log.operatorName)
        put("operatorRole", log.operatorRole)
        put("module", log.module)
        put("actionType", log.actionType)
        put("targetName", log.targetName)
        put("quantityChange", log.quantityChange)
        put("unitType", log.unitType)
        put("costAmount", log.costAmount)
        put("details", log.details)
        put("reason", log.reason)
        if (log.metadata.isNotEmpty()) {
          val metaObj = JSONObject()
          log.metadata.forEach { (k, v) -> metaObj.put(k, v) }
          put("metadata", metaObj)
        }
      }
      arr.put(obj)
    }
    getPrefs(context).edit().putString(KEY_AUDIT_LOGS, arr.toString()).apply()
  }

  fun loadAuditLogs(context: Context): List<AuditLogEntry>? {
    val str = getPrefs(context).getString(KEY_AUDIT_LOGS, null) ?: return null
    return try {
      val arr = JSONArray(str)
      val list = mutableListOf<AuditLogEntry>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val metaMap = mutableMapOf<String, String>()
        val metaObj = o.optJSONObject("metadata")
        if (metaObj != null) {
          val keys = metaObj.keys()
          while (keys.hasNext()) {
            val key = keys.next()
            metaMap[key] = metaObj.optString(key, "")
          }
        }
        list.add(
          AuditLogEntry(
            id = o.optString("id", UUID.randomUUID().toString()),
            timestamp = o.optLong("timestamp", System.currentTimeMillis()),
            operatorName = o.optString("operatorName", "Staff"),
            operatorRole = o.optString("operatorRole", "Staff"),
            module = o.optString("module", AuditModule.PHARMACY.displayName),
            actionType = o.optString("actionType", AuditActionType.WASTAGE_WRITE_OFF.displayName),
            targetName = o.optString("targetName", ""),
            quantityChange = o.optDouble("quantityChange", 0.0),
            unitType = o.optString("unitType", ""),
            costAmount = o.optDouble("costAmount", 0.0),
            details = o.optString("details", ""),
            reason = o.optString("reason", ""),
            metadata = metaMap
          )
        )
      }
      list
    } catch (_: Exception) {
      null
    }
  }
}

