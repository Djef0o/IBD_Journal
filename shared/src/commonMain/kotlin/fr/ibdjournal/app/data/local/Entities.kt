package fr.ibdjournal.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import fr.ibdjournal.app.data.model.Diagnosis
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import fr.ibdjournal.app.data.model.Checkup
import fr.ibdjournal.app.data.model.DoseLog
import fr.ibdjournal.app.data.model.DoseStatus
import fr.ibdjournal.app.data.model.LabResult
import fr.ibdjournal.app.data.model.LabQualifier
import fr.ibdjournal.app.data.model.Sex
import fr.ibdjournal.app.data.model.LabTest
import fr.ibdjournal.app.data.model.CheckupType
import fr.ibdjournal.app.data.model.Meal
import fr.ibdjournal.app.data.model.MealType
import fr.ibdjournal.app.data.model.Medication
import fr.ibdjournal.app.data.model.Product
import fr.ibdjournal.app.data.model.Profile
import fr.ibdjournal.app.data.model.ReminderSchedule
import fr.ibdjournal.app.data.model.RepeatUnit
import fr.ibdjournal.app.data.model.Stool
import fr.ibdjournal.app.data.model.Weight
import fr.ibdjournal.app.data.model.nowEpochMillis
import kotlinx.datetime.LocalDate

@Entity(tableName = "meals", indices = [Index("dateEpochDay")])
data class MealEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateEpochDay: Long,
    val mealType: MealType,
    val description: String = "",
    val photoPath: String? = null,
    val productBarcode: String? = null,
    val productName: String? = null,
    val createdAt: Long = nowEpochMillis(),
)

@Entity(tableName = "stools", indices = [Index("dateEpochDay")])
data class StoolEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateEpochDay: Long,
    val bristolType: Int,
    val bloodLevel: Int,
    val mucusLevel: Int,
    val painLevel: Int,
    val fatigueLevel: Int,
    val comment: String = "",
    val createdAt: Long = nowEpochMillis(),
    /** Added in version 5: SQL default identical to that of migration 4 → 5. */
    @ColumnInfo(defaultValue = "0") val urgency: Boolean = false,
    @ColumnInfo(defaultValue = "0") val nocturnal: Boolean = false,
    /** Added in version 8. */
    @ColumnInfo(defaultValue = "0") val falseUrge: Boolean = false,
)

/** Open Food Facts product cache, by barcode. */
@Entity(tableName = "products")
data class ProductEntity(
    @PrimaryKey val barcode: String,
    val name: String?,
    val brand: String?,
    val nutriscore: String?,
    val imageUrl: String?,
    val ingredients: String?,
    val fetchedAt: Long = nowEpochMillis(),
)

/**
 * Meal with the full product sheet from the Open Food Facts cache. The meal only stores
 * barcode and name; image, brand and Nutri-Score come from `products`.
 */
data class MealWithProduct(
    @Embedded val meal: MealEntity,
    @Relation(parentColumn = "productBarcode", entityColumn = "barcode")
    val product: ProductEntity?,
)

// --- Mappers entity <-> domain model ---

fun MealWithProduct.toMeal(): Meal {
    val base = meal.toMeal()
    return if (product != null) base.copy(product = product.toProduct()) else base
}

fun MealEntity.toMeal() = Meal(
    id = id,
    date = LocalDate.fromEpochDays(dateEpochDay),
    type = mealType,
    description = description,
    photoUri = photoPath,
    product = productBarcode?.let {
        Product(
            barcode = it,
            name = productName,
            brand = null,
            nutriscore = null,
            imageUrl = null,
            ingredients = null
        )
    },
)

fun Meal.toMealEntity() = MealEntity(
    id = id,
    dateEpochDay = date.toEpochDays(),
    mealType = type,
    description = description,
    photoPath = photoUri,
    productBarcode = product?.barcode,
    productName = product?.name,
)

fun StoolEntity.toStool() = Stool(
    id = id,
    date = LocalDate.fromEpochDays(dateEpochDay),
    bristolType = bristolType,
    bloodLevel = bloodLevel,
    mucusLevel = mucusLevel,
    painLevel = painLevel,
    fatigueLevel = fatigueLevel,
    comment = comment,
    createdAt = createdAt,
    urgency = urgency,
    nocturnal = nocturnal,
    falseUrge = falseUrge,
)

fun Stool.toStoolEntity() = StoolEntity(
    id = id,
    dateEpochDay = date.toEpochDays(),
    bristolType = bristolType,
    bloodLevel = bloodLevel,
    mucusLevel = mucusLevel,
    painLevel = painLevel,
    fatigueLevel = fatigueLevel,
    comment = comment,
    createdAt = createdAt,
    urgency = urgency,
    nocturnal = nocturnal,
    falseUrge = falseUrge,
)

/** Lab results (version 5; threshold and reference values in version 6). */
@Entity(tableName = "lab_results", indices = [Index("test", "dateEpochDay")])
data class LabResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val test: LabTest,
    val value: Double,
    val dateEpochDay: Long,
    val note: String,
    /** null = exact result: nullable column, added without a default value. */
    val qualifier: LabQualifier? = null,
    val referenceLow: Double? = null,
    val referenceHigh: Double? = null,
)

/** Confirmed or missed doses (version 5): one row per treatment and per occurrence. */
@Entity(
    tableName = "dose_logs",
    indices = [Index(value = ["medicationId", "scheduledAt"], unique = true)],
)
data class DoseLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicationId: Long,
    val scheduledAt: Long,
    val status: DoseStatus,
    val loggedAt: Long,
)

fun LabResultEntity.toLabResult() = LabResult(
    id = id,
    test = test,
    value = value,
    date = LocalDate.fromEpochDays(dateEpochDay),
    note = note,
    qualifier = qualifier ?: LabQualifier.EXACT,
    referenceLow = referenceLow,
    referenceHigh = referenceHigh,
)

fun LabResult.toLabResultEntity() = LabResultEntity(
    id = id,
    test = test,
    value = value,
    dateEpochDay = date.toEpochDays(),
    note = note,
    qualifier = qualifier.takeIf { it != LabQualifier.EXACT },
    referenceLow = referenceLow,
    referenceHigh = referenceHigh,
)

fun DoseLogEntity.toDoseLog() = DoseLog(
    id = id,
    medicationId = medicationId,
    scheduledAt = scheduledAt,
    status = status,
    loggedAt = loggedAt,
)

fun DoseLog.toDoseLogEntity() = DoseLogEntity(
    id = id,
    medicationId = medicationId,
    scheduledAt = scheduledAt,
    status = status,
    loggedAt = loggedAt,
)

fun ProductEntity.toProduct() = Product(
    barcode = barcode,
    name = name,
    brand = brand,
    nutriscore = nutriscore,
    imageUrl = imageUrl,
    ingredients = ingredients,
)

fun Product.toProductEntity() = ProductEntity(
    barcode = barcode,
    name = name,
    brand = brand,
    nutriscore = nutriscore,
    imageUrl = imageUrl,
    ingredients = ingredients,
)

/** A single row (id = [ProfileEntity.SINGLE_ID]): the app only handles one profile. */
@Entity(tableName = "profile")
data class ProfileEntity(
    @PrimaryKey val id: Int = SINGLE_ID,
    val firstName: String,
    val lastName: String,
    val birthDateEpochDay: Long?,
    /** Added in version 6. */
    val sex: Sex? = null,
    /** Added in version 10. */
    val diagnosis: Diagnosis? = null,
) {
    companion object {
        const val SINGLE_ID = 1
    }
}

/** Scheduling columns shared by treatments and checkups. */
data class ScheduleColumns(
    val reminderEnabled: Boolean,
    val startDateEpochDay: Long,
    val hour: Int,
    val minute: Int,
    val repeatEvery: Int,
    val repeatUnit: RepeatUnit,
)

@Entity(tableName = "medications")
data class MedicationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val dosage: String,
    @Embedded val schedule: ScheduleColumns,
    val createdAt: Long = nowEpochMillis(),
    /** Added in version 4: SQL default identical to that of migration 3 → 4. */
    @ColumnInfo(defaultValue = "0") val refillAlert: Boolean = false,
    val stockEndEpochDay: Long? = null,
    /** Added in version 14: intakes left (null: not counted) and the threshold of the low-stock alert. */
    val stockDoses: Int? = null,
    @ColumnInfo(defaultValue = "7") val lowStockDoses: Int = 7,
    /**
     * Added in version 16: doses in a box, the day of a dose that starts one (null: the first dose),
     * how many days ahead the reorder alert comes, and at what time.
     */
    @ColumnInfo(defaultValue = "1") val dosesPerBox: Int = 1,
    val newBoxEpochDay: Long? = null,
    @ColumnInfo(defaultValue = "7") val refillLeadDays: Int = 7,
    @ColumnInfo(defaultValue = "10") val refillHour: Int = 10,
    @ColumnInfo(defaultValue = "0") val refillMinute: Int = 0,
)

@Entity(tableName = "checkups")
data class CheckupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: CheckupType,
    val note: String,
    @Embedded val schedule: ScheduleColumns,
    val createdAt: Long = nowEpochMillis(),
)

fun ProfileEntity.toProfile() = Profile(
    firstName = firstName,
    lastName = lastName,
    birthDate = birthDateEpochDay?.let { LocalDate.fromEpochDays(it) },
    sex = sex,
    diagnosis = diagnosis,
)

fun Profile.toProfileEntity() = ProfileEntity(
    firstName = firstName,
    lastName = lastName,
    birthDateEpochDay = birthDate?.toEpochDays(),
    sex = sex,
    diagnosis = diagnosis,
)

fun ScheduleColumns.toSchedule() = ReminderSchedule(
    enabled = reminderEnabled,
    startDate = LocalDate.fromEpochDays(startDateEpochDay),
    hour = hour,
    minute = minute,
    repeatEvery = repeatEvery,
    repeatUnit = repeatUnit,
)

fun ReminderSchedule.toColumns() = ScheduleColumns(
    reminderEnabled = enabled,
    startDateEpochDay = startDate.toEpochDays(),
    hour = hour,
    minute = minute,
    repeatEvery = repeatEvery,
    repeatUnit = repeatUnit,
)

fun MedicationEntity.toMedication() = Medication(
    id = id,
    name = name,
    dosage = dosage,
    schedule = schedule.toSchedule(),
    refillAlert = refillAlert,
    stockEndDate = stockEndEpochDay?.let { LocalDate.fromEpochDays(it) },
    stockDoses = stockDoses,
    lowStockDoses = lowStockDoses,
    dosesPerBox = dosesPerBox,
    newBoxDate = newBoxEpochDay?.let { LocalDate.fromEpochDays(it) },
    refillLeadDays = refillLeadDays,
    refillHour = refillHour,
    refillMinute = refillMinute,
)

fun Medication.toMedicationEntity() = MedicationEntity(
    id = id,
    name = name,
    dosage = dosage,
    schedule = schedule.toColumns(),
    refillAlert = refillAlert,
    stockEndEpochDay = stockEndDate?.toEpochDays(),
    stockDoses = stockDoses,
    lowStockDoses = lowStockDoses,
    dosesPerBox = dosesPerBox,
    newBoxEpochDay = newBoxDate?.toEpochDays(),
    refillLeadDays = refillLeadDays,
    refillHour = refillHour,
    refillMinute = refillMinute,
)

fun CheckupEntity.toCheckup() = Checkup(
    id = id,
    type = type,
    note = note,
    schedule = schedule.toSchedule(),
)

fun Checkup.toCheckupEntity() = CheckupEntity(
    id = id,
    type = type,
    note = note,
    schedule = schedule.toColumns(),
)

/** Body weight (version 9). */
@Entity(tableName = "weights", indices = [Index("dateEpochDay")])
data class WeightEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateEpochDay: Long,
    val kg: Double,
)

fun WeightEntity.toWeight() = Weight(
    id = id,
    date = LocalDate.fromEpochDays(dateEpochDay),
    kg = kg,
)

fun Weight.toWeightEntity() = WeightEntity(
    id = id,
    dateEpochDay = date.toEpochDays(),
    kg = kg,
)
