package com.example

import com.example.data.OcrSpatialLine
import com.example.data.SpectrometerTextParser
import com.example.model.ComponentInspection
import com.example.model.ELEMENT_SYMBOLS
import com.example.model.EquipmentRecord
import com.example.model.EquipmentTemplateType
import com.example.model.FieldCategory
import com.example.model.InspectionReportMeta
import com.example.model.PartStatus
import com.example.model.SectionType
import com.example.model.TemplateFieldDef
import com.example.model.TemplatePresets
import com.example.model.TemplateSchemaConfig
import com.example.model.WorkOrderRecord
import com.example.util.ReportExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipInputStream

class InspectionLogicTest {

    @Test
    fun ballValveTemplateHas23PartsMatchingAttachment() {
        val parts = TemplatePresets.buildPartsForTemplate(EquipmentTemplateType.BALL_VALVE_O, 1L)
        assertEquals(23, parts.size)
        assertEquals("1.1.1", parts.first().codeSuffix)
        assertEquals("阀腔", parts.first().partName)
        assertEquals("阀杆", parts[4].partName)
        assertEquals(5L, parts[4].calloutNumber)
        assertEquals("铭牌", parts.last().partName)
    }

    @Test
    fun cuZnImpurityComputesCorrectSum() {
        val part = ComponentInspection(
            status = PartStatus.VERIFIED.name,
            materialType = "金属",
            elements = mapOf("Fe" to 70.1, "Cr" to 18.2, "Cu" to 0.15, "Zn" to 0.05)
        )
        assertEquals("0.20%", part.computeCuZnImpurityDisplay())

        val nonMetal = ComponentInspection(
            status = PartStatus.NON_METAL.name,
            materialType = "非金属",
            elements = mapOf("Cu" to 1.0)
        )
        assertEquals("0%", nonMetal.computeCuZnImpurityDisplay())
    }

    @Test
    fun offlineSpectrometerParserExtractsMultiColumnElementsPpmAndGrade() {
        val spatialLines = listOf(
            OcrSpatialLine("Alloy: SS 304", left = 10, top = 10, right = 140, bottom = 36),
            OcrSpatialLine("Fe", left = 10, top = 50, right = 45, bottom = 76),
            OcrSpatialLine("70.42%", left = 120, top = 51, right = 200, bottom = 77),
            OcrSpatialLine("Cr", left = 240, top = 50, right = 275, bottom = 76),
            OcrSpatialLine("18.15", left = 320, top = 52, right = 390, bottom = 78),
            OcrSpatialLine("Ni 8.92%   Cu 180ppm   Zn <LOD", left = 10, top = 95, right = 380, bottom = 121)
        )
        val parsed = SpectrometerTextParser.parseFromSpatialLines(spatialLines, ELEMENT_SYMBOLS)
        assertEquals("金属", parsed.materialType)
        assertEquals("SS304", parsed.detectedGrade)
        assertEquals(70.42, parsed.elements["Fe"]!!, 0.001)
        assertEquals(18.15, parsed.elements["Cr"]!!, 0.001)
        assertEquals(8.92, parsed.elements["Ni"]!!, 0.001)
        assertEquals(0.018, parsed.elements["Cu"]!!, 0.0001)
        assertFalse(parsed.elements.containsKey("Zn"))
        assertTrue(parsed.ndElements.contains("Zn"))
    }

    @Test
    fun olympusVantaRealPhotoLayoutParses6061GradeLightElementAndTiltedRows() {
        // Mirrors real Olympus Vanta screen capture (Photo 1 & 2) with 4 columns, [Ni] box, OCR typos, and ND rows
        val lines = listOf(
            OcrSpatialLine("6061 5052-plus", left = 40, top = 40, right = 260, bottom = 68),
            OcrSpatialLine("6061", left = 180, top = 85, right = 290, bottom = 135),
            OcrSpatialLine("El", left = 40, top = 160, right = 80, bottom = 188),
            OcrSpatialLine("%", left = 150, top = 162, right = 185, bottom = 190),
            OcrSpatialLine("+/- 3σ", left = 270, top = 165, right = 350, bottom = 193),
            OcrSpatialLine("6061", left = 390, top = 167, right = 460, bottom = 195),

            // Tilted rows (value centerY shifts +10..15px downward to the right)
            OcrSpatialLine("LE", left = 42, top = 210, right = 85, bottom = 240),
            OcrSpatialLine("99.43", left = 148, top = 218, right = 225, bottom = 248),
            OcrSpatialLine("0.16", left = 275, top = 224, right = 335, bottom = 254),

            OcrSpatialLine("Fe", left = 42, top = 265, right = 82, bottom = 295),
            OcrSpatialLine("O.198", left = 148, top = 275, right = 225, bottom = 305),
            OcrSpatialLine("0.083", left = 275, top = 281, right = 345, bottom = 311),

            OcrSpatialLine("Cu", left = 42, top = 320, right = 85, bottom = 350),
            OcrSpatialLine("0,147", left = 148, top = 330, right = 225, bottom = 360),
            OcrSpatialLine("0.043", left = 275, top = 336, right = 345, bottom = 366),

            OcrSpatialLine("Cr", left = 42, top = 375, right = 82, bottom = 405),
            OcrSpatialLine("0.11", left = 148, top = 385, right = 215, bottom = 415),
            OcrSpatialLine("0.11", left = 275, top = 391, right = 335, bottom = 421),

            // Red highlight box around Ni often OCRs as [Ni] or Nl
            OcrSpatialLine("[Ni]", left = 40, top = 430, right = 92, bottom = 460),
            OcrSpatialLine("0.110", left = 148, top = 440, right = 225, bottom = 470),
            OcrSpatialLine("0.044", left = 275, top = 446, right = 345, bottom = 476),

            // ND row must NOT pick up +/- 3sigma (<0.14) or tolerance bar numbers
            OcrSpatialLine("Ti", left = 42, top = 485, right = 80, bottom = 515),
            OcrSpatialLine("ND", left = 148, top = 495, right = 195, bottom = 525),
            OcrSpatialLine("<0.14", left = 275, top = 501, right = 345, bottom = 531),

            // Missing % column for Mn should NOT fall back to +/- 3sigma column
            OcrSpatialLine("Mn", left = 42, top = 540, right = 82, bottom = 570),
            OcrSpatialLine("0.062", left = 275, top = 556, right = 345, bottom = 586)
        )

        val parsed = SpectrometerTextParser.parseFromSpatialLines(lines, ELEMENT_SYMBOLS)
        assertEquals("金属", parsed.materialType)
        assertEquals("6061", parsed.detectedGrade)
        assertEquals(99.43, parsed.detectedLightElementPct!!, 0.001)
        assertEquals(0.198, parsed.elements["Fe"]!!, 0.0001)
        assertEquals(0.147, parsed.elements["Cu"]!!, 0.0001)
        assertEquals(0.11, parsed.elements["Cr"]!!, 0.0001)
        assertEquals(0.11, parsed.elements["Ni"]!!, 0.0001)
        assertFalse(parsed.elements.containsKey("Ti"))
        assertTrue(parsed.ndElements.contains("Ti"))
        assertFalse(parsed.elements.containsKey("Mn"))
    }

    @Test
    fun olympusVantaMissingRowAndMissingHeadersNeverCauseRowOrColumnShift() {
        // Photo 3 style: 10-degree tilt, NO "%" or "+/- 3sigma" headers recognized,
        // and Fe's "%" value was missed by OCR -> Fe MUST stay empty instead of stealing Ni's 0.132 or Fe's 3sigma 0.065!
        val lines = listOf(
            OcrSpatialLine("6061", left = 180, top = 40, right = 270, bottom = 80),

            // Tilted column: as Y increases by +55 per row, X shifts right by +8 and Y shifts down by -14 across columns
            OcrSpatialLine("LE", left = 40, top = 120, right = 78, bottom = 148),
            OcrSpatialLine("99.29", left = 135, top = 108, right = 205, bottom = 136),
            OcrSpatialLine("0.14", left = 250, top = 96, right = 308, bottom = 124),

            OcrSpatialLine("Cu", left = 48, top = 175, right = 88, bottom = 203),
            OcrSpatialLine("0.172", left = 143, top = 163, right = 213, bottom = 191),
            OcrSpatialLine("0.038", left = 258, top = 151, right = 323, bottom = 179),

            // Fe has NO % value recognized, only its +/- 3sigma (0.065) and grade bar numbers (0.00 / 0.70)
            OcrSpatialLine("Fe", left = 56, top = 230, right = 94, bottom = 258),
            OcrSpatialLine("0.065", left = 266, top = 206, right = 331, bottom = 234),
            OcrSpatialLine("0.70", left = 375, top = 196, right = 425, bottom = 218),

            // Ni is next row down — must keep 0.132 cleanly without shifting up to Fe!
            OcrSpatialLine("Nl", left = 64, top = 285, right = 102, bottom = 313),
            OcrSpatialLine("0.132", left = 159, top = 273, right = 229, bottom = 301),
            OcrSpatialLine("0.039", left = 274, top = 261, right = 339, bottom = 289),

            OcrSpatialLine("Cr", left = 72, top = 340, right = 110, bottom = 368),
            OcrSpatialLine("0.125", left = 167, top = 328, right = 237, bottom = 356),
            OcrSpatialLine("0.097", left = 282, top = 316, right = 347, bottom = 344),

            OcrSpatialLine("Ti", left = 80, top = 395, right = 116, bottom = 423),
            OcrSpatialLine("ND", left = 175, top = 383, right = 218, bottom = 411),
            OcrSpatialLine("<0.10", left = 290, top = 371, right = 355, bottom = 399)
        )

        val parsed = SpectrometerTextParser.parseFromSpatialLines(lines, ELEMENT_SYMBOLS)
        assertEquals("6061", parsed.detectedGrade)
        assertEquals(99.29, parsed.detectedLightElementPct!!, 0.001)
        assertEquals(0.172, parsed.elements["Cu"]!!, 0.0001)
        assertFalse("Fe must NOT steal 3sigma 0.065 or Ni's 0.132", parsed.elements.containsKey("Fe"))
        assertEquals(0.132, parsed.elements["Ni"]!!, 0.0001)
        assertEquals(0.125, parsed.elements["Cr"]!!, 0.0001)
        assertFalse(parsed.elements.containsKey("Ti"))
        assertTrue(parsed.ndElements.contains("Ti"))
    }

    @Test
    fun ndAndNoneAbbreviationsSupportedInOcrAndInlineText() {
        assertTrue(SpectrometerTextParser.isNdOrNoneToken("ND"))
        assertTrue(SpectrometerTextParser.isNdOrNoneToken("N.D."))
        assertTrue(SpectrometerTextParser.isNdOrNoneToken("N/D"))
        assertTrue(SpectrometerTextParser.isNdOrNoneToken("N0"))
        assertTrue(SpectrometerTextParser.isNdOrNoneToken("<LOD"))
        assertTrue(SpectrometerTextParser.isNdOrNoneToken("无"))
        assertTrue(SpectrometerTextParser.isNdOrNoneToken("未检出"))
        assertTrue(SpectrometerTextParser.isNdOrNoneToken("N/A"))
        assertTrue(SpectrometerTextParser.isNdOrNoneToken("NA"))
        assertTrue(SpectrometerTextParser.isNdOrNoneToken("NONE"))
        assertTrue(SpectrometerTextParser.isNdOrNoneToken("NIL"))
        assertTrue(SpectrometerTextParser.isNdOrNoneToken("--"))
        assertFalse(SpectrometerTextParser.isNdOrNoneToken("Ni-Cr"))
        assertFalse(SpectrometerTextParser.isNdOrNoneToken("35CrMo"))
        assertFalse(SpectrometerTextParser.isNdOrNoneToken("0.11"))

        val lines = listOf(
            OcrSpatialLine("Nov 20-188", left = 40, top = 10, right = 180, bottom = 35),
            OcrSpatialLine("35CrMo", left = 40, top = 40, right = 140, bottom = 65),
            OcrSpatialLine("El", left = 40, top = 80, right = 75, bottom = 105),
            OcrSpatialLine("%", left = 150, top = 80, right = 185, bottom = 105),
            OcrSpatialLine("+/- 3σ", left = 260, top = 80, right = 340, bottom = 105),
            OcrSpatialLine("Fe", left = 40, top = 120, right = 75, bottom = 148),
            OcrSpatialLine("97.20", left = 148, top = 120, right = 215, bottom = 148),
            OcrSpatialLine("Cr", left = 40, top = 160, right = 75, bottom = 188),
            OcrSpatialLine("1.05", left = 148, top = 160, right = 205, bottom = 188),
            OcrSpatialLine("Ti", left = 40, top = 200, right = 75, bottom = 228),
            OcrSpatialLine("ND", left = 148, top = 200, right = 195, bottom = 228),
            OcrSpatialLine("<0.10", left = 265, top = 200, right = 335, bottom = 228),
            OcrSpatialLine("Mn", left = 40, top = 240, right = 75, bottom = 268),
            OcrSpatialLine("无", left = 148, top = 240, right = 185, bottom = 268),
            OcrSpatialLine("Cu", left = 40, top = 280, right = 75, bottom = 308),
            OcrSpatialLine("未检出", left = 148, top = 280, right = 220, bottom = 308),
            OcrSpatialLine("V", left = 40, top = 320, right = 75, bottom = 348),
            OcrSpatialLine("N/A", left = 148, top = 320, right = 198, bottom = 348),
            OcrSpatialLine("Nb", left = 40, top = 360, right = 75, bottom = 388),
            OcrSpatialLine("--", left = 148, top = 360, right = 185, bottom = 388),
            OcrSpatialLine("Mo 0.22  W N.D.  Co NONE", left = 40, top = 405, right = 380, bottom = 433)
        )
        val parsed = SpectrometerTextParser.parseFromSpatialLines(lines, ELEMENT_SYMBOLS)
        assertEquals(97.20, parsed.elements["Fe"]!!, 0.001)
        assertEquals(1.05, parsed.elements["Cr"]!!, 0.001)
        assertEquals(0.22, parsed.elements["Mo"]!!, 0.001)
        assertTrue(parsed.ndElements.containsAll(setOf("Ti", "Mn", "Cu", "V", "Nb", "W", "Co")))
        assertFalse(parsed.ndElements.contains("Ni"))
        assertFalse(parsed.elements.containsKey("Ti"))
        assertFalse(parsed.elements.containsKey("Mn"))
    }

    @Test
    fun xlsxExportRespectsMaintainedFieldsRemovesCaliberAndEmbedsPhotos() {
        val tempPhoto = File.createTempFile("spectra_test_", ".jpg")
        try {
            // Minimal valid JPEG SOI/EOI bytes for attachment packaging verification
            tempPhoto.writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))

            val baseFields = TemplateSchemaConfig.defaultFields().map {
                if (it.key == "elem_Zr") it.copy(enabled = false) else it
            } + listOf(
                TemplateFieldDef(
                    key = "custom_pressure",
                    label = "设计压力",
                    category = FieldCategory.EQUIPMENT_INFO,
                    enabled = true,
                    isBuiltIn = false,
                    isCoreRequired = false,
                    enableWaterfallCandidates = true,
                    sortOrder = 100
                ),
                TemplateFieldDef(
                    key = "elem_C",
                    label = "C",
                    category = FieldCategory.ELEMENT,
                    enabled = true,
                    isBuiltIn = false,
                    isCoreRequired = false,
                    enableWaterfallCandidates = false,
                    sortOrder = 101
                )
            )
            val customConfig = TemplateSchemaConfig(baseFields)

            val meta = InspectionReportMeta(processName = "炼铁工序", docTitle = "设备材质表")
            val eq = EquipmentRecord(
                id = "eq_1",
                sequenceNo = 1L,
                tagNumber = "11XV-11272A",
                equipmentName = "切断O型球阀",
                specModel = "MODEL500S10",
                systemName = "冶铁",
                sectionType = SectionType.EQUIPMENT.name,
                customFields = mapOf("custom_pressure" to "PN16")
            )
            val part = ComponentInspection(
                id = "p_5",
                equipmentId = "eq_1",
                codeNumber = "1.1.5",
                componentGroup = "阀体",
                partName = "阀杆",
                quantity = "1",
                status = PartStatus.VERIFIED.name,
                materialType = "金属",
                detectedGrade = "SS304",
                activityDescription = "阀门启闭传动轴",
                photoPath = tempPhoto.absolutePath,
                elements = mapOf("Fe" to 70.4, "Cr" to 18.2, "Ni" to 8.9, "C" to 0.06),
                ndElements = setOf("Ti", "Mn")
            )

            val xlsxBytes = ReportExporter.buildTemplateXlsxBytes(meta, listOf(eq to listOf(part)), customConfig)
            assertTrue(xlsxBytes.isNotEmpty())

            val entries = mutableMapOf<String, ByteArray>()
            ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    entries[entry.name] = zis.readBytes()
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val expectedPaths = listOf(
                "[Content_Types].xml",
                "_rels/.rels",
                "xl/workbook.xml",
                "xl/_rels/workbook.xml.rels",
                "xl/styles.xml",
                "xl/worksheets/sheet1.xml",
                "xl/worksheets/_rels/sheet1.xml.rels",
                "xl/drawings/drawing1.xml",
                "xl/drawings/_rels/drawing1.xml.rels",
                "xl/media/image1.jpg"
            )
            expectedPaths.forEach { path ->
                assertTrue("Missing OOXML entry $path", entries.containsKey(path))
            }

            val contentTypes = entries["[Content_Types].xml"]!!.toString(Charsets.UTF_8)
            assertTrue(contentTypes.contains("image/jpeg"))
            assertTrue(contentTypes.contains("/xl/drawings/drawing1.xml"))

            val sheet1 = entries["xl/worksheets/sheet1.xml"]!!.toString(Charsets.UTF_8)
            assertFalse("Standalone caliber column should be removed", sheet1.contains("口径/压力"))
            assertTrue(sheet1.contains("11XV-11272A"))
            assertTrue(sheet1.contains("设计压力"))
            assertTrue(sheet1.contains("PN16"))
            assertTrue(sheet1.contains("<t>C</t>"))
            assertFalse("Disabled Zr element should be omitted", sheet1.contains("<t>Zr</t>"))
            assertTrue(sheet1.contains("<v>0.06</v>"))
            assertTrue(sheet1.contains("<t>ND</t>"))
            assertTrue(sheet1.contains("ht=\"72\" customHeight=\"1\""))
            assertTrue(sheet1.contains("<drawing r:id=\"rId1\"/>"))

            val drawing1 = entries["xl/drawings/drawing1.xml"]!!.toString(Charsets.UTF_8)
            assertTrue(drawing1.contains("<a:blip r:embed=\"rId1\"/>"))
        } finally {
            tempPhoto.delete()
        }
    }

    @Test
    fun workOrderScopedExportIncludesOrderHeaderAndOnlyEmbedsPhotographedParts() {
        val tempPhoto = File.createTempFile("spectra_wo_test_", ".jpg")
        try {
            tempPhoto.writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))

            val workOrder = WorkOrderRecord(
                id = "wo_1",
                orderNumber = "WO-20261201-01",
                customerName = "宝钢二期",
                inspectorName = "张工"
            )
            val meta = InspectionReportMeta(processName = "炼铁工序", docTitle = "设备材质表")
            val fileName = ReportExporter.defaultXlsxFileName(meta, workOrder)
            assertTrue("Filename should start with work order number", fileName.startsWith("WO-20261201-01_"))

            val eq = EquipmentRecord(
                id = "eq_wo_1",
                workOrderId = workOrder.id,
                sequenceNo = 1L,
                tagNumber = "11XV-2001A",
                equipmentName = "切断O型球阀",
                sectionType = SectionType.EQUIPMENT.name
            )
            val photographedPart = ComponentInspection(
                id = "p_1",
                equipmentId = eq.id,
                codeNumber = "1.1.1",
                componentGroup = "阀体",
                partName = "阀腔",
                status = PartStatus.VERIFIED.name,
                photoPath = tempPhoto.absolutePath,
                elements = mapOf("Fe" to 71.2)
            )
            val unphotographedNextPart = ComponentInspection(
                id = "p_2",
                equipmentId = eq.id,
                codeNumber = "1.1.2",
                componentGroup = "阀体",
                partName = "阀体",
                status = PartStatus.VERIFIED.name,
                photoPath = "",
                elements = mapOf("Fe" to 70.8)
            )

            val xlsxBytes = ReportExporter.buildTemplateXlsxBytes(
                meta = meta,
                items = listOf(eq to listOf(photographedPart, unphotographedNextPart)),
                workOrder = workOrder
            )
            val entries = mutableMapOf<String, ByteArray>()
            ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    entries[entry.name] = zis.readBytes()
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val sheet1 = entries["xl/worksheets/sheet1.xml"]!!.toString(Charsets.UTF_8)
            assertTrue("Sheet1 should include work order header", sheet1.contains("工单号：WO-20261201-01"))
            assertTrue("Sheet1 should include customer name", sheet1.contains("客户/项目：宝钢二期"))
            assertTrue("Sheet1 should include inspector name", sheet1.contains("质检员：张工"))
            assertTrue("Unphotographed part row should display 未拍照", sheet1.contains("<t>未拍照</t>"))
            assertTrue("First part photo should be embedded", entries.containsKey("xl/media/image1.jpg"))
            assertFalse("Unphotographed next part must NOT embed a second photo", entries.containsKey("xl/media/image2.jpg"))
        } finally {
            tempPhoto.delete()
        }
    }

    @Test
    fun workOrderRepositoryCrudAndReportScoping() = kotlinx.coroutines.runBlocking {
        val dao = FakeInspectionDao()
        val repo = com.example.data.InspectionRepository(dao)

        val woA = repo.createWorkOrder("WO-2026-001", "项目A", "张工", "首检").getOrThrow()
        val woB = repo.createWorkOrder("WO-2026-002", "项目B", "李工", "复检").getOrThrow()
        assertTrue("Duplicate work order number must fail", repo.createWorkOrder("wo-2026-001").isFailure)

        repo.createEquipmentWithTemplate(
            workOrderId = woA.id,
            sequenceNo = 1L,
            tagNumber = "11XV-1001",
            equipmentName = "切断O型球阀",
            specModel = "DN80 PN16",
            systemName = "主系统",
            sectionType = SectionType.EQUIPMENT,
            workshopLocation = "",
            infraType = "",
            templateType = EquipmentTemplateType.BALL_VALVE_O
        ).getOrThrow()

        repo.createEquipmentWithTemplate(
            workOrderId = woB.id,
            sequenceNo = 1L,
            tagNumber = "22XV-2001",
            equipmentName = "通用阀门",
            specModel = "DN50 PN16",
            systemName = "辅助系统",
            sectionType = SectionType.EQUIPMENT,
            workshopLocation = "",
            infraType = "",
            templateType = EquipmentTemplateType.GENERAL_VALVE
        ).getOrThrow()

        val reportA = repo.fetchEquipmentsWithPartsByWorkOrder(woA.id).getOrThrow()
        val reportB = repo.fetchEquipmentsWithPartsByWorkOrder(woB.id).getOrThrow()
        val reportAll = repo.fetchAllEquipmentsWithParts().getOrThrow()

        assertEquals(1, reportA.size)
        assertEquals("11XV-1001", reportA.first().first.tagNumber)
        assertEquals(23, reportA.first().second.size)
        assertEquals(1, reportB.size)
        assertEquals("22XV-2001", reportB.first().first.tagNumber)
        assertEquals(8, reportB.first().second.size)
        assertEquals(2, reportAll.size)

        repo.deleteWorkOrder(woA.id).getOrThrow()
        assertEquals(1, dao.getAllWorkOrdersOnce().size)
        assertEquals(woB.id, dao.getAllWorkOrdersOnce().first().id)
        assertEquals(1, repo.fetchAllEquipmentsWithParts().getOrThrow().size)
    }

    private class FakeInspectionDao : com.example.data.local.InspectionDao {
        private var meta: com.example.data.local.ReportMetaEntity? = null
        private var templateConfig: com.example.data.local.TemplateConfigEntity? = null
        private val candidates = mutableListOf<com.example.data.local.FieldCandidateEntity>()
        private val workOrders = mutableListOf<com.example.data.local.WorkOrderEntity>()
        private val equipments = mutableListOf<com.example.data.local.EquipmentEntity>()
        private val parts = mutableListOf<com.example.data.local.ComponentPartEntity>()

        override fun observeMeta() = kotlinx.coroutines.flow.flowOf(meta)
        override suspend fun upsertMeta(meta: com.example.data.local.ReportMetaEntity) { this.meta = meta }
        override fun observeTemplateConfig() = kotlinx.coroutines.flow.flowOf(templateConfig)
        override suspend fun getTemplateConfigOnce() = templateConfig
        override suspend fun upsertTemplateConfig(config: com.example.data.local.TemplateConfigEntity) { templateConfig = config }
        override fun observeAllCandidates() = kotlinx.coroutines.flow.flowOf(candidates.toList())
        override suspend fun findCandidate(fieldKey: String, value: String) =
            candidates.firstOrNull { it.fieldKey == fieldKey && it.value == value }
        override suspend fun upsertCandidate(candidate: com.example.data.local.FieldCandidateEntity) {
            candidates.removeAll { it.id == candidate.id }
            candidates.add(candidate)
        }
        override suspend fun deleteCandidate(fieldKey: String, value: String) {
            candidates.removeAll { it.fieldKey == fieldKey && it.value == value }
        }
        override fun observeWorkOrders() = kotlinx.coroutines.flow.flowOf(workOrders.toList())
        override suspend fun getAllWorkOrdersOnce() = workOrders.toList()
        override suspend fun findWorkOrderByNumber(orderNumber: String) =
            workOrders.firstOrNull { it.orderNumber.equals(orderNumber, ignoreCase = true) }
        override suspend fun insertWorkOrder(workOrder: com.example.data.local.WorkOrderEntity) {
            workOrders.removeAll { it.id == workOrder.id }
            workOrders.add(workOrder)
        }
        override suspend fun updateWorkOrder(workOrder: com.example.data.local.WorkOrderEntity) = insertWorkOrder(workOrder)
        override suspend fun touchWorkOrder(workOrderId: String, updatedAt: Long) {
            val idx = workOrders.indexOfFirst { it.id == workOrderId }
            if (idx >= 0) workOrders[idx] = workOrders[idx].copy(updatedAt = updatedAt)
        }
        override suspend fun deleteWorkOrderById(workOrderId: String) {
            workOrders.removeAll { it.id == workOrderId }
        }
        override fun observeEquipments() = kotlinx.coroutines.flow.flowOf(equipments.toList())
        override fun observeEquipmentsByWorkOrder(workOrderId: String) =
            kotlinx.coroutines.flow.flowOf(equipments.filter { it.workOrderId == workOrderId })
        override suspend fun getAllEquipmentsOnce() = equipments.toList()
        override suspend fun getEquipmentsByWorkOrderOnce(workOrderId: String) =
            equipments.filter { it.workOrderId == workOrderId }
        override fun observeParts(equipmentId: String) =
            kotlinx.coroutines.flow.flowOf(parts.filter { it.equipmentId == equipmentId })
        override suspend fun getPartsForEquipmentOnce(equipmentId: String) =
            parts.filter { it.equipmentId == equipmentId }
        override suspend fun getAllPartsOnce() = parts.toList()
        override suspend fun insertEquipment(equipment: com.example.data.local.EquipmentEntity) {
            equipments.removeAll { it.id == equipment.id }
            equipments.add(equipment)
        }
        override suspend fun insertParts(parts: List<com.example.data.local.ComponentPartEntity>) {
            parts.forEach { insertPart(it) }
        }
        override suspend fun insertPart(part: com.example.data.local.ComponentPartEntity) {
            parts.removeAll { it.id == part.id }
            parts.add(part)
        }
        override suspend fun updatePart(part: com.example.data.local.ComponentPartEntity) = insertPart(part)
        override suspend fun updatePartPhotoPath(partId: String, photoPath: String, updatedAt: Long) {
            val idx = parts.indexOfFirst { it.id == partId }
            if (idx >= 0) parts[idx] = parts[idx].copy(photoPath = photoPath, updatedAt = updatedAt)
        }
        override suspend fun deletePartById(partId: String) { parts.removeAll { it.id == partId } }
        override suspend fun updateEquipmentTotalParts(equipmentId: String, totalParts: Long, updatedAt: Long) {
            val idx = equipments.indexOfFirst { it.id == equipmentId }
            if (idx >= 0) equipments[idx] = equipments[idx].copy(totalParts = totalParts, updatedAt = updatedAt)
        }
        override suspend fun updateEquipmentCounts(equipmentId: String, totalParts: Long, completedParts: Long, updatedAt: Long) {
            val idx = equipments.indexOfFirst { it.id == equipmentId }
            if (idx >= 0) equipments[idx] = equipments[idx].copy(totalParts = totalParts, completedParts = completedParts, updatedAt = updatedAt)
        }
        override suspend fun updateEquipmentCompletedParts(equipmentId: String, completedParts: Long, updatedAt: Long) {
            val idx = equipments.indexOfFirst { it.id == equipmentId }
            if (idx >= 0) equipments[idx] = equipments[idx].copy(completedParts = completedParts, updatedAt = updatedAt)
        }
        override suspend fun deleteEquipmentById(equipmentId: String) {
            equipments.removeAll { it.id == equipmentId }
            parts.removeAll { it.equipmentId == equipmentId }
        }
        override suspend fun deleteEquipmentsByWorkOrderId(workOrderId: String) {
            val ids = equipments.filter { it.workOrderId == workOrderId }.map { it.id }.toSet()
            equipments.removeAll { it.workOrderId == workOrderId }
            parts.removeAll { it.equipmentId in ids }
        }
    }
}
