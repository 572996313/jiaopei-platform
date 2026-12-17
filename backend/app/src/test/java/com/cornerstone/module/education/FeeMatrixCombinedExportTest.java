package com.cornerstone.module.education;

import com.cornerstone.module.education.fee.dto.FeeAttendanceView;
import com.cornerstone.module.education.fee.dto.FeeLedgerItemView;
import com.cornerstone.module.education.fee.dto.FeeMonthlyView;
import com.cornerstone.module.education.fee.support.FeeMatrixCombinedExportBuilder;
import com.cornerstone.module.education.fee.support.FeeMatrixCombinedExportBuilder.ClassSheet;
import com.cornerstone.module.education.fee.support.FeeMatrixCombinedExportBuilder.ItemRef;
import com.cornerstone.module.education.fee.support.FeeMatrixCombinedExportBuilder.ParentContact;
import com.cornerstone.module.education.fee.support.FeeMatrixCombinedExportBuilder.StudentBlock;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 收费出勤表（合表版）：一个班一张 sheet，学员块内对齐家长、收费与逐月出勤。
 *
 * <p>块高固定为「出勤天数 + 项目数 + 小计」，合并区域与表尾汇总一旦偏移，财务打印出来就会错行，
 * 所以把文件读回来按单元格坐标核对，不看 builder 入参。</p>
 */
class FeeMatrixCombinedExportTest {

    private static final long ITEM_TUITION = 1L;
    private static final long ITEM_MEAL = 2L;
    private static final long ITEM_DELAY = 3L;

    private static final int HEADER_TOP_ROW = 2;
    private static final int HEADER_ROW = 3;
    private static final int COL_MOTHER_PHONE = 6;
    private static final int COL_ALIPAY_PHONE = 7;
    private static final int COL_ITEM = 8;
    private static final int COL_MONTHS = 9;
    private static final int COL_STANDARD = 10;
    private static final int COL_RECEIVABLE = 13;
    private static final int COL_PAID = 14;
    private static final int COL_UNPAID = 15;
    private static final int COL_STATUS = 16;
    private static final int COL_DAILY_RATE = 17;
    private static final int FIRST_MONTH_COLUMN = 18;
    /** 两个月 → 月份列 S/T，合计发生 U，结余 V，备注 W。 */
    private static final int TOTAL_COLUMN = FIRST_MONTH_COLUMN + 2;
    private static final int BALANCE_COLUMN = TOTAL_COLUMN + 1;
    private static final int REMARK_COLUMN = BALANCE_COLUMN + 1;

    @Test
    void 每个班一张sheet且标题与两行表头对齐() throws IOException {
        try (XSSFWorkbook workbook = open(build())) {
            assertEquals(1, workbook.getNumberOfSheets());
            Sheet sheet = workbook.getSheetAt(0);
            assertEquals("雅趣小班", sheet.getSheetName());
            assertEquals("国兴校区 雅趣小班 26 年下半年 收费出勤表", text(sheet, 0, 0));
            assertEquals("单位：元", text(sheet, 1, 0));

            assertEquals("序号", text(sheet, HEADER_TOP_ROW, 0));
            assertEquals("学号", text(sheet, HEADER_TOP_ROW, 1));
            assertEquals("姓名", text(sheet, HEADER_TOP_ROW, 2));
            assertEquals("家长情况", text(sheet, HEADER_TOP_ROW, 3));
            assertEquals("父亲", text(sheet, HEADER_ROW, 3));
            assertEquals("父亲电话", text(sheet, HEADER_ROW, 4));
            assertEquals("母亲", text(sheet, HEADER_ROW, 5));
            assertEquals("母亲电话", text(sheet, HEADER_ROW, COL_MOTHER_PHONE));
            assertEquals("支付宝绑定电话", text(sheet, HEADER_ROW, COL_ALIPAY_PHONE));
            assertEquals("收费内容", text(sheet, HEADER_TOP_ROW, COL_ITEM));
            assertEquals("日标准", text(sheet, HEADER_TOP_ROW, COL_DAILY_RATE));
            assertEquals("26 年下半年出勤费用情况", text(sheet, HEADER_TOP_ROW, FIRST_MONTH_COLUMN));
            assertEquals("8月", text(sheet, HEADER_ROW, FIRST_MONTH_COLUMN));
            assertEquals("9月", text(sheet, HEADER_ROW, FIRST_MONTH_COLUMN + 1));
            assertEquals("合计发生", text(sheet, HEADER_TOP_ROW, TOTAL_COLUMN));
            assertEquals("结余", text(sheet, HEADER_TOP_ROW, BALANCE_COLUMN));
            assertEquals("备注", text(sheet, HEADER_TOP_ROW, BALANCE_COLUMN + 1));

            assertTrue(hasMerge(sheet, HEADER_TOP_ROW, HEADER_ROW, 0, 0), "序号应纵跨两行表头");
            assertTrue(hasMerge(sheet, HEADER_TOP_ROW, HEADER_TOP_ROW, 3, COL_ALIPAY_PHONE),
                "家长情况应横跨五列");
            assertTrue(hasMerge(sheet, HEADER_TOP_ROW, HEADER_TOP_ROW,
                FIRST_MONTH_COLUMN, FIRST_MONTH_COLUMN + 1), "月份组标题应横跨月份列");
        }
    }

    @Test
    void 学员块按出勤天数项目小计排且身份列纵向合并() throws IOException {
        try (XSSFWorkbook workbook = open(build())) {
            Sheet sheet = workbook.getSheetAt(0);

            // 张三：出勤天数 → 保教费 → 伙食费 → 延时费(占位) → 小计
            assertEquals("S001", text(sheet, 4, 1));
            assertEquals("张三", text(sheet, 4, 2));
            assertEquals("张父", text(sheet, 4, 3));
            assertEquals("13800000001", text(sheet, 4, 4));
            assertEquals("张母", text(sheet, 4, 5));
            assertEquals("13800000002", text(sheet, 4, COL_MOTHER_PHONE), "母亲电话单独成列");
            assertEquals("13900000001", text(sheet, 4, COL_ALIPAY_PHONE),
                "支付宝绑定电话只取主联系人（这里是父亲）维护的");
            assertEquals("出勤天数", text(sheet, 4, COL_ITEM));
            assertEquals(9.0, number(sheet, 4, FIRST_MONTH_COLUMN), 0.001);
            assertEquals(0.0, number(sheet, 4, FIRST_MONTH_COLUMN + 1), 0.001);

            assertEquals("保教费", text(sheet, 5, COL_ITEM));
            assertEquals(5.5, number(sheet, 5, COL_MONTHS), 0.001);
            assertEquals(1500.0, number(sheet, 5, COL_STANDARD), 0.001);
            assertEquals("", text(sheet, 5, COL_DAILY_RATE), "按月项目不显示日标准");
            assertEquals(750.0, number(sheet, 5, FIRST_MONTH_COLUMN), 0.001);
            assertEquals(750.0, number(sheet, 5, TOTAL_COLUMN), 0.001);

            assertEquals("伙食费", text(sheet, 6, COL_ITEM));
            assertEquals(30.0, number(sheet, 6, COL_DAILY_RATE), 0.001, "按天项目单独占日标准列");
            assertEquals(270.0, number(sheet, 6, FIRST_MONTH_COLUMN), 0.001);

            assertEquals("延时费", text(sheet, 7, COL_ITEM), "配置里启用但没建行的项目也占位");
            assertEquals("", text(sheet, 7, FIRST_MONTH_COLUMN));

            assertEquals("小计", text(sheet, 8, COL_ITEM));
            assertEquals(11850.0, number(sheet, 8, COL_RECEIVABLE), 0.001);
            assertEquals(12600.0, number(sheet, 8, COL_PAID), 0.001);
            assertEquals(-750.0, number(sheet, 8, COL_UNPAID), 0.001);
            assertEquals("在收", text(sheet, 8, COL_STATUS), "实际情况放在小计行");
            assertEquals(1020.0, number(sheet, 8, TOTAL_COLUMN), 0.001);
            assertEquals(11580.0, number(sheet, 8, BALANCE_COLUMN), 0.001);
            assertEquals("上学期有半托", text(sheet, 4, REMARK_COLUMN));
            assertEquals("1", text(sheet, 4, 0));

            for (int column : new int[]{0, 1, 2, 3, 4, 5, COL_MOTHER_PHONE,
                COL_ALIPAY_PHONE, REMARK_COLUMN}) {
                assertTrue(hasMerge(sheet, 4, 8, column, column),
                    "第 " + column + " 列应在学员块内纵向合并");
            }
        }
    }

    @Test
    void 缺父或母时留空并回落到其他联系人的支付宝电话() throws IOException {
        try (XSSFWorkbook workbook = open(build())) {
            Sheet sheet = workbook.getSheetAt(0);
            // 李四没有父亲，母亲也不是主联系人；支付宝电话收集不到父母时落到其他联系人
            assertEquals("李四", text(sheet, 9, 2));
            assertEquals("", text(sheet, 9, 3));
            assertEquals("", text(sheet, 9, 4));
            assertEquals("李母", text(sheet, 9, 5));
            assertEquals("13800000003", text(sheet, 9, COL_MOTHER_PHONE));
            assertEquals("13700000009", text(sheet, 9, COL_ALIPAY_PHONE),
                "母亲没维护支付宝电话时取其他联系人");
            assertEquals("已结清", text(sheet, 13, COL_STATUS));
        }
    }

    @Test
    void 父母都维护支付宝电话时只取主联系人的() throws IOException {
        StudentBlock student = new StudentBlock("S003", "王五",
            List.of(new ParentContact("father", "王父", "13800000004", "13900000001", false),
                new ParentContact("mother", "王母", "13800000005", "13900000005", true)),
            "active", null, List.of(), List.of(), List.of(),
            money("0"), money("0"), money("0"), money("0"), money("0"));
        byte[] bytes = FeeMatrixCombinedExportBuilder.build(List.of(
            classSheet("雅趣小班", List.of(student))));
        try (XSSFWorkbook workbook = open(bytes)) {
            assertEquals("13900000005",
                text(workbook.getSheetAt(0), 4, COL_ALIPAY_PHONE), "父亲的号码不拼接进来");
        }
    }

    @Test
    void 表尾先给出勤与项目合计再给总计() throws IOException {
        try (XSSFWorkbook workbook = open(build())) {
            Sheet sheet = workbook.getSheetAt(0);

            assertEquals("合计", text(sheet, 14, 0));
            assertEquals("出勤天数", text(sheet, 14, COL_ITEM));
            assertEquals(19.0, number(sheet, 14, FIRST_MONTH_COLUMN), 0.001);
            assertEquals(39.0, number(sheet, 14, TOTAL_COLUMN), 0.001);

            assertEquals("保教费", text(sheet, 15, COL_ITEM));
            assertEquals(1250.0, number(sheet, 15, FIRST_MONTH_COLUMN), 0.001);
            assertEquals(1500.0, number(sheet, 15, FIRST_MONTH_COLUMN + 1), 0.001);
            assertEquals(2750.0, number(sheet, 15, TOTAL_COLUMN), 0.001);

            assertEquals("伙食费", text(sheet, 16, COL_ITEM));
            assertEquals(870.0, number(sheet, 16, FIRST_MONTH_COLUMN), 0.001);
            assertEquals(0.0, number(sheet, 16, FIRST_MONTH_COLUMN + 1), 0.001);

            assertEquals("延时费", text(sheet, 17, COL_ITEM), "表尾也要给未建行的项目留合计行");

            assertEquals("总计", text(sheet, 18, 0));
            assertEquals(2120.0, number(sheet, 18, FIRST_MONTH_COLUMN), 0.001);
            assertEquals(1500.0, number(sheet, 18, FIRST_MONTH_COLUMN + 1), 0.001);
            assertEquals(2620.0, number(sheet, 18, TOTAL_COLUMN), 0.001);
            assertEquals(18980.0, number(sheet, 18, BALANCE_COLUMN), 0.001);
        }
    }

    @Test
    void 全表按九号字收窄列宽并保持一页宽打印() throws IOException {
        try (XSSFWorkbook workbook = open(build())) {
            assertEquals(9, (int) workbook.getFontAt(0).getFontHeightInPoints(),
                "默认字体决定列宽单位，统一 9 号字才能压窄");
            Sheet sheet = workbook.getSheetAt(0);
            assertEquals(11 * 256, sheet.getColumnWidth(COL_ITEM));
            assertEquals(9 * 256, sheet.getColumnWidth(FIRST_MONTH_COLUMN));
            assertEquals(18 * 256, sheet.getColumnWidth(REMARK_COLUMN));
            assertTrue(sheet.getFitToPage());
            assertEquals(1, (int) sheet.getPrintSetup().getFitWidth());
            assertEquals(0, (int) sheet.getPrintSetup().getFitHeight());
            assertTrue(sheet.getPrintSetup().getLandscape());
        }
    }

    @Test
    void 多班级各出一张sheet且重名自动加序号() throws IOException {
        byte[] bytes = FeeMatrixCombinedExportBuilder.build(List.of(
            classSheet("雅趣小班", List.of(studentZhang())),
            classSheet("雅趣小班", List.of(studentLi()))));
        try (XSSFWorkbook workbook = open(bytes)) {
            assertEquals(2, workbook.getNumberOfSheets());
            assertEquals("雅趣小班", workbook.getSheetAt(0).getSheetName());
            assertEquals("雅趣小班(2)", workbook.getSheetAt(1).getSheetName());
            assertEquals("S001", text(workbook.getSheetAt(0), 4, 1));
            assertEquals("S002", text(workbook.getSheetAt(1), 4, 1));
        }
    }

    // ------------------------------------------------------------------ 造数

    private static byte[] build() {
        return FeeMatrixCombinedExportBuilder.build(List.of(classSheet("雅趣小班", null)));
    }

    private static ClassSheet classSheet(String className, List<StudentBlock> students) {
        return new ClassSheet("国兴校区", className, "26 年下半年",
            List.of(YearMonth.of(2026, 8), YearMonth.of(2026, 9)),
            List.of(new ItemRef(ITEM_TUITION, "保教费"),
                new ItemRef(ITEM_MEAL, "伙食费"),
                new ItemRef(ITEM_DELAY, "延时费")),
            students == null ? List.of(studentZhang(), studentLi()) : students);
    }

    private static StudentBlock studentZhang() {
        List<FeeLedgerItemView> items = List.of(
            item(11L, ITEM_TUITION, "保教费", "monthly", "5.5", "1500", null,
                "0", "0", "8250", "9000", "-750", "750", "8250"),
            item(12L, ITEM_MEAL, "伙食费", "daily", "6", "600", "30",
                "0", "0", "3600", "3600", "0", "270", "3600"));
        List<FeeMonthlyView> monthly = List.of(
            monthly(21L, 11L, ITEM_TUITION, "保教费", 2026, 8, "0.5", "750", "750"),
            monthly(22L, 12L, ITEM_MEAL, "伙食费", 2026, 8, "1", "270", "270"),
            monthly(23L, 11L, ITEM_TUITION, "保教费", 2026, 9, "0", "0", "0"),
            monthly(24L, 12L, ITEM_MEAL, "伙食费", 2026, 9, "0", "0", "0"));
        List<FeeAttendanceView> attendance = List.of(
            attendance(31L, 2026, 8, "9"),
            attendance(32L, 2026, 9, "0"));
        return new StudentBlock("S001", "张三", parents(true), "active", "上学期有半托",
            items, monthly, attendance,
            money("11850"), money("12600"), money("-750"), money("1020"), money("11580"));
    }

    private static StudentBlock studentLi() {
        List<FeeLedgerItemView> items = List.of(
            item(13L, ITEM_TUITION, "保教费", "monthly", "5.5", "1500", null,
                "0", "0", "8250", "9000", "-750", "2000", "8500"),
            item(14L, ITEM_MEAL, "伙食费", "daily", "6", "600", "30",
                "0", "0", "3600", "0", "3600", "600", "-600"));
        List<FeeMonthlyView> monthly = List.of(
            monthly(25L, 13L, ITEM_TUITION, "保教费", 2026, 8, "0.5", "750", "500"),
            monthly(26L, 14L, ITEM_MEAL, "伙食费", 2026, 8, "1", "600", "600"),
            monthly(27L, 13L, ITEM_TUITION, "保教费", 2026, 9, "1", "1500", "1500"),
            monthly(28L, 14L, ITEM_MEAL, "伙食费", 2026, 9, "0", "0", "0"));
        List<FeeAttendanceView> attendance = List.of(
            attendance(33L, 2026, 8, "10"),
            attendance(34L, 2026, 9, "20"));
        return new StudentBlock("S002", "李四", parents(false), "settled", null,
            items, monthly, attendance,
            money("11850"), money("9000"), money("2850"), money("1600"), money("7400"));
    }

    private static List<ParentContact> parents(boolean withFather) {
        if (withFather) {
            return List.of(
                new ParentContact("father", "张父", "13800000001", "13900000001", true),
                new ParentContact("mother", "张母", "13800000002", "13900000002", false));
        }
        // 母亲不维护支付宝电话，主联系人也不是母亲 → 支付宝列回落到主联系人
        return List.of(
            new ParentContact("mother", "李母", "13800000003", null, false),
            new ParentContact("guardian", "李监护", "13700000009", "13700000009", true));
    }

    private static FeeLedgerItemView item(long id, long feeItemId, String name, String mode,
                                          String months, String monthlyStandard, String dailyRate,
                                          String opening, String deduction, String receivable,
                                          String paid, String unpaid, String occurrence,
                                          String balance) {
        return new FeeLedgerItemView(id, feeItemId, "CODE-" + feeItemId, name, mode,
            decimal(months), decimal(monthlyStandard), decimal(dailyRate),
            decimal(opening), decimal(deduction), decimal(receivable),
            decimal(paid), decimal(unpaid), decimal(occurrence), decimal(balance),
            "PRICE", null);
    }

    private static FeeMonthlyView monthly(long id, long ledgerItemId, long feeItemId, String name,
                                          int year, int month, String factor,
                                          String auto, String occurrence) {
        return new FeeMonthlyView(id, ledgerItemId, feeItemId, name, "monthly",
            LocalDate.of(year, month, 1), decimal(factor), decimal(auto), decimal(occurrence),
            false, null);
    }

    private static FeeAttendanceView attendance(long id, int year, int month, String days) {
        return new FeeAttendanceView(id, LocalDate.of(year, month, 1), decimal(days),
            decimal(days), false, "AUTO", null);
    }

    private static BigDecimal money(String value) {
        return decimal(value);
    }

    private static BigDecimal decimal(String value) {
        return value == null ? null : new BigDecimal(value);
    }

    // ------------------------------------------------------------------ 读取辅助

    private static XSSFWorkbook open(byte[] bytes) throws IOException {
        return new XSSFWorkbook(new ByteArrayInputStream(bytes));
    }

    private static String text(Sheet sheet, int rowIndex, int column) {
        Row row = sheet.getRow(rowIndex);
        if (row == null) {
            return null;
        }
        Cell cell = row.getCell(column);
        return cell == null ? null : cell.getStringCellValue();
    }

    private static double number(Sheet sheet, int rowIndex, int column) {
        Row row = sheet.getRow(rowIndex);
        Cell cell = row == null ? null : row.getCell(column);
        return cell == null ? 0 : cell.getNumericCellValue();
    }

    private static boolean hasMerge(Sheet sheet, int firstRow, int lastRow,
                                    int firstColumn, int lastColumn) {
        for (CellRangeAddress region : sheet.getMergedRegions()) {
            if (region.getFirstRow() == firstRow && region.getLastRow() == lastRow
                && region.getFirstColumn() == firstColumn
                && region.getLastColumn() == lastColumn) {
                return true;
            }
        }
        return false;
    }
}
