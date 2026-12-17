package com.cornerstone.module.education.fee.support;

import com.cornerstone.module.education.fee.dto.FeeAttendanceView;
import com.cornerstone.module.education.fee.dto.FeeLedgerItemView;
import com.cornerstone.module.education.fee.dto.FeeMonthlyView;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.WorkbookUtil;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * 收费出勤表（合表版）导出：一个工作簿内每个班级一张 sheet，每张 sheet 按学员块对齐。
 *
 * <p>与 {@link FeeMatrixExportBuilder}（拆成家长/收费/出勤三张 sheet）并存：合表版对齐财务
 * 手工维护的台账，园长和财务打开就是「一个班一张表、一个学员一大块」，方便直接打印与签字。
 * 三张 sheet 的版本保留给需要按部分筛选核对的场景。</p>
 *
 * <pre>
 *   第 1 行  标题：校区 + 班级 + 学期 + 收费出勤表（整行合并）
 *   第 2 行  单位：元（整行合并、右对齐）
 *   第 3 行  表头（上）：序号/学号/姓名 | 家长情况(跨 5 列) | 收费列 | 出勤费用情况(跨月份列) | 合计发生/结余/备注
 *   第 4 行  表头（下）：父亲 / 父亲电话 / 母亲 / 母亲电话 / 支付宝绑定电话 | 8月 9月 …
 *   学员块   出勤天数行 + 每个收费项目一行 + 小计行；
 *            序号/学号/姓名/父亲/父亲电话/母亲/母亲电话/支付宝绑定电话/备注 在块内纵向合并
 *   表尾     出勤天数合计行 + 各项目逐月合计行 + 总计行
 * </pre>
 *
 * <p>写计算后的数值，不写公式：财务要在 Excel 里自己筛选取和，公式跨 sheet/跨工作簿容易出 #REF!。</p>
 */
public final class FeeMatrixCombinedExportBuilder {

    private static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("M月");
    private static final int TITLE_ROW = 0;
    private static final int UNIT_ROW = 1;
    private static final int HEADER_TOP_ROW = 2;
    private static final int HEADER_ROW = 3;
    private static final int FIRST_DATA_ROW = 4;

    // 固定列（月份列从 FIRST_MONTH_COL 开始，长度由学期起止决定）
    private static final int COL_INDEX = 0;
    private static final int COL_STUDENT_NO = 1;
    private static final int COL_STUDENT_NAME = 2;
    private static final int COL_FATHER = 3;
    private static final int COL_FATHER_PHONE = 4;
    private static final int COL_MOTHER = 5;
    private static final int COL_MOTHER_PHONE = 6;
    private static final int COL_ALIPAY_PHONE = 7;
    private static final int COL_ITEM = 8;
    private static final int COL_MONTHS = 9;
    private static final int COL_STANDARD = 10;
    private static final int COL_OPENING = 11;
    private static final int COL_DEDUCTION = 12;
    private static final int COL_RECEIVABLE = 13;
    private static final int COL_PAID = 14;
    private static final int COL_UNPAID = 15;
    private static final int COL_STATUS = 16;
    private static final int COL_DAILY_RATE = 17;
    private static final int FIRST_MONTH_COL = 18;

    private FeeMatrixCombinedExportBuilder() {
    }

    /** 项目列定义：配置里启用但该学员没建行的项目也要占一行（源表的延时费）。 */
    public record ItemRef(Long feeItemId, String itemName) {
    }

    /** 家长联系人：关系值存字典原始值，本类负责翻译与挑选父/母列。 */
    public record ParentContact(String relationType, String parentName, String parentPhone,
                                String alipayPhone, boolean primary) {
    }

    /** 一个学员的导出数据，金额与发生额全部由服务端算好。 */
    public record StudentBlock(
        String studentNo,
        String studentName,
        List<ParentContact> parents,
        String status,
        String remark,
        List<FeeLedgerItemView> items,
        List<FeeMonthlyView> monthly,
        List<FeeAttendanceView> attendance,
        BigDecimal receivable,
        BigDecimal paid,
        BigDecimal unpaid,
        BigDecimal totalOccurrence,
        BigDecimal balance
    ) {
    }

    /** 一个班级一张 sheet：同班共享学期月份与项目列，块内按学员纵向排。 */
    public record ClassSheet(
        String campusName,
        String className,
        String termName,
        List<YearMonth> months,
        List<ItemRef> itemRefs,
        List<StudentBlock> students
    ) {
    }

    public static byte[] build(List<ClassSheet> classSheets) {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Styles styles = new Styles(workbook);
            Set<String> usedSheetNames = new HashSet<>();
            for (ClassSheet classSheet : classSheets) {
                writeClassSheet(workbook, styles, usedSheetNames, classSheet);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException exception) {
            throw new UncheckedIOException("生成收费出勤表(合表)失败", exception);
        }
    }

    private static void writeClassSheet(XSSFWorkbook workbook, Styles styles,
                                        Set<String> usedSheetNames, ClassSheet classSheet) {
        List<YearMonth> months = classSheet.months();
        List<ItemRef> itemRefs = classSheet.itemRefs();
        List<StudentBlock> students = classSheet.students();
        int totalColumn = FIRST_MONTH_COL + months.size() + 2;
        Sheet sheet = workbook.createSheet(uniqueSheetName(usedSheetNames, classSheet.className()));

        writeTitle(sheet, styles, totalColumn, classSheet);
        writeHeader(sheet, styles, months, classSheet.termName(), totalColumn);

        int rowCursor = FIRST_DATA_ROW;
        int index = 1;
        for (StudentBlock student : students) {
            rowCursor = writeStudentBlock(sheet, styles, months, itemRefs, student, index++, rowCursor);
        }
        writeFooter(sheet, styles, months, itemRefs, students, rowCursor);

        setColumnWidths(sheet, months.size());
        sheet.createFreezePane(3, FIRST_DATA_ROW);
        // 打印：A3 横向、缩到一页宽、每页重复表头两行与前 3 列（序号/学号/姓名）；
        // 页边距压到 0.25 英寸，少缩一点、打印字号就能大一点
        sheet.setFitToPage(true);
        sheet.getPrintSetup().setPaperSize((short) 8); // 8 = Excel 纸张代码 A3
        sheet.getPrintSetup().setLandscape(true);
        sheet.getPrintSetup().setFitWidth((short) 1);
        sheet.getPrintSetup().setFitHeight((short) 0);
        sheet.setMargin(Sheet.LeftMargin, 0.25);
        sheet.setMargin(Sheet.RightMargin, 0.25);
        sheet.setMargin(Sheet.TopMargin, 0.4);
        sheet.setMargin(Sheet.BottomMargin, 0.4);
        // 打开即缩到 85%：列压窄后 1920 屏一屏能看到全部字段，1366 屏也不用横向拖
        sheet.setZoom(85);
        sheet.setRepeatingRows(new CellRangeAddress(HEADER_TOP_ROW, HEADER_ROW, -1, -1));
        sheet.setRepeatingColumns(new CellRangeAddress(-1, -1, COL_INDEX, COL_STUDENT_NAME));
    }

    /** sheet 名用班级名：去掉 Excel 非法字符并截到 31 字符，重名时追加序号。 */
    private static String uniqueSheetName(Set<String> used, String className) {
        String base = WorkbookUtil.createSafeSheetName(
            className == null || className.isBlank() ? "收费出勤表" : className);
        String candidate = base;
        int suffix = 2;
        while (!used.add(candidate)) {
            String tail = "(" + suffix++ + ")";
            candidate = base.length() + tail.length() > 31
                ? base.substring(0, 31 - tail.length()) + tail
                : base + tail;
        }
        return candidate;
    }

    // ------------------------------------------------------------------ 标题与表头

    private static void writeTitle(Sheet sheet, Styles styles, int totalColumn,
                                   ClassSheet classSheet) {
        Row titleRow = sheet.createRow(TITLE_ROW);
        titleRow.setHeightInPoints(24);
        Cell title = titleRow.createCell(COL_INDEX);
        title.setCellValue(joinTitle(classSheet.campusName(), classSheet.className(),
            classSheet.termName()));
        title.setCellStyle(styles.title);
        merge(sheet, TITLE_ROW, TITLE_ROW, COL_INDEX, totalColumn);

        Row unitRow = sheet.createRow(UNIT_ROW);
        Cell unit = unitRow.createCell(COL_INDEX);
        unit.setCellValue("单位：元");
        unit.setCellStyle(styles.textRight);
        merge(sheet, UNIT_ROW, UNIT_ROW, COL_INDEX, totalColumn);
    }

    private static String joinTitle(String campusName, String className, String termName) {
        StringBuilder title = new StringBuilder();
        for (String part : new String[]{campusName, className, termName}) {
            if (part != null && !part.isBlank()) {
                title.append(part).append(' ');
            }
        }
        return title.append("收费出勤表").toString();
    }

    private static void writeHeader(Sheet sheet, Styles styles, List<YearMonth> months,
                                    String termName, int totalColumn) {
        Row top = sheet.createRow(HEADER_TOP_ROW);
        Row bottom = sheet.createRow(HEADER_ROW);
        // 9 号字两行表头各给 20 磅，既放得下「家长情况」也放得下「支付宝绑定电话」不折行
        top.setHeightInPoints(20);
        bottom.setHeightInPoints(20);
        for (int column = COL_INDEX; column <= totalColumn; column++) {
            setText(top, column, "", styles.header);
            setText(bottom, column, "", styles.header);
        }

        // 纵跨两行的固定列
        String[] stacked = new String[COL_DAILY_RATE + 1];
        stacked[COL_INDEX] = "序号";
        stacked[COL_STUDENT_NO] = "学号";
        stacked[COL_STUDENT_NAME] = "姓名";
        stacked[COL_ITEM] = "收费内容";
        stacked[COL_MONTHS] = "收费月数";
        stacked[COL_STANDARD] = "收费标准";
        stacked[COL_OPENING] = "上期结余";
        stacked[COL_DEDUCTION] = "其他抵扣";
        stacked[COL_RECEIVABLE] = "应收金额";
        stacked[COL_PAID] = "实际收款";
        stacked[COL_UNPAID] = "未收费";
        stacked[COL_STATUS] = "实际情况";
        stacked[COL_DAILY_RATE] = "日标准";
        for (int column = COL_INDEX; column <= COL_DAILY_RATE; column++) {
            if (stacked[column] != null) {
                setText(top, column, stacked[column], styles.header);
                merge(sheet, HEADER_TOP_ROW, HEADER_ROW, column, column);
            }
        }

        // 家长情况横跨五列，下一行再分父/母与支付宝绑定电话
        setText(top, COL_FATHER, "家长情况", styles.header);
        merge(sheet, HEADER_TOP_ROW, HEADER_TOP_ROW, COL_FATHER, COL_ALIPAY_PHONE);
        setText(bottom, COL_FATHER, "父亲", styles.header);
        setText(bottom, COL_FATHER_PHONE, "父亲电话", styles.header);
        setText(bottom, COL_MOTHER, "母亲", styles.header);
        setText(bottom, COL_MOTHER_PHONE, "母亲电话", styles.header);
        setText(bottom, COL_ALIPAY_PHONE, "支付宝绑定电话", styles.header);

        // 月份组表头：出勤费用情况
        int lastMonthColumn = FIRST_MONTH_COL + months.size() - 1;
        setText(top, FIRST_MONTH_COL,
            (termName == null || termName.isBlank() ? "学期" : termName) + "出勤费用情况",
            styles.header);
        merge(sheet, HEADER_TOP_ROW, HEADER_TOP_ROW, FIRST_MONTH_COL, lastMonthColumn);
        for (int index = 0; index < months.size(); index++) {
            setText(bottom, FIRST_MONTH_COL + index, months.get(index).format(MONTH_LABEL),
                styles.header);
        }

        // 尾部三列：合计发生 / 结余 / 备注
        String[] tailLabels = {"合计发生", "结余", "备注"};
        for (int index = 0; index < tailLabels.length; index++) {
            int column = FIRST_MONTH_COL + months.size() + index;
            setText(top, column, tailLabels[index], styles.header);
            merge(sheet, HEADER_TOP_ROW, HEADER_ROW, column, column);
        }
    }

    // ------------------------------------------------------------------ 学员块

    private static int writeStudentBlock(Sheet sheet, Styles styles, List<YearMonth> months,
                                         List<ItemRef> itemRefs, StudentBlock student,
                                         int studentIndex, int blockStart) {
        int itemCount = Math.max(itemRefs.size(), 1);
        int subtotalRowIndex = blockStart + itemCount + 1;
        int blockEnd = subtotalRowIndex;
        int tail = FIRST_MONTH_COL + months.size();

        Map<Long, FeeLedgerItemView> itemById = new HashMap<>();
        student.items().forEach(item -> itemById.put(item.feeItemId(), item));
        Map<String, BigDecimal> occurrence = new HashMap<>();
        for (FeeMonthlyView row : student.monthly()) {
            occurrence.merge(itemMonthKey(row.feeItemId(), YearMonth.from(row.billingMonth())),
                nz(row.occurrenceAmount()), BigDecimal::add);
        }
        Map<YearMonth, BigDecimal> daysByMonth = new HashMap<>();
        for (FeeAttendanceView attendance : student.attendance()) {
            daysByMonth.merge(YearMonth.from(attendance.billingMonth()),
                nz(attendance.attendanceDays()), BigDecimal::add);
        }

        // 先把整块格子画出来再填值：合并区域里没有单元格的那几格会缺边框，打印出来像断了一截
        for (int offset = 0; offset <= blockEnd - blockStart; offset++) {
            fillRow(sheet.createRow(blockStart + offset), tail + 2, styles.text);
        }

        // 第一行固定「出勤天数」：月份格是出勤天数，收费列除项目名外全空
        Row attendanceRow = sheet.getRow(blockStart);
        setText(attendanceRow, COL_ITEM, "出勤天数", styles.text);
        for (int index = 0; index < months.size(); index++) {
            setQty(attendanceRow, FIRST_MONTH_COL + index,
                daysByMonth.getOrDefault(months.get(index), BigDecimal.ZERO), styles.qty);
        }

        for (int itemIndex = 0; itemIndex < itemCount; itemIndex++) {
            ItemRef ref = itemIndex < itemRefs.size() ? itemRefs.get(itemIndex) : null;
            FeeLedgerItemView item = ref == null ? null : itemById.get(ref.feeItemId());
            Row row = sheet.getRow(blockStart + 1 + itemIndex);
            writeItemCells(styles, row, months, occurrence, item, ref, tail);
        }

        Row subtotal = sheet.getRow(subtotalRowIndex);
        setText(subtotal, COL_ITEM, "小计", styles.bold);
        setMoney(subtotal, COL_RECEIVABLE, student.receivable(), styles.money);
        setMoney(subtotal, COL_PAID, student.paid(), styles.money);
        setMoney(subtotal, COL_UNPAID, student.unpaid(), styles.money);
        setText(subtotal, COL_STATUS, statusLabel(student.status()), styles.text);
        for (int index = 0; index < months.size(); index++) {
            setMoney(subtotal, FIRST_MONTH_COL + index,
                totalOfMonth(student, months.get(index)), styles.money);
        }
        setMoney(subtotal, tail, student.totalOccurrence(), styles.money);
        setMoney(subtotal, tail + 1, student.balance(), styles.money);

        // 学员身份列与备注在整块内纵向合并，避免每行重复；值写在块首行
        setText(sheet.getRow(blockStart), COL_INDEX, String.valueOf(studentIndex), styles.text);
        setText(sheet.getRow(blockStart), COL_STUDENT_NO, student.studentNo(), styles.text);
        setText(sheet.getRow(blockStart), COL_STUDENT_NAME, student.studentName(), styles.text);
        ParentContact father = firstByRelation(student.parents(), "father");
        ParentContact mother = firstByRelation(student.parents(), "mother");
        setText(sheet.getRow(blockStart), COL_FATHER, father == null ? "" : father.parentName(),
            styles.text);
        setText(sheet.getRow(blockStart), COL_FATHER_PHONE,
            father == null ? "" : father.parentPhone(), styles.text);
        setText(sheet.getRow(blockStart), COL_MOTHER, mother == null ? "" : mother.parentName(),
            styles.text);
        setText(sheet.getRow(blockStart), COL_MOTHER_PHONE,
            mother == null ? "" : mother.parentPhone(), styles.text);
        setText(sheet.getRow(blockStart), COL_ALIPAY_PHONE, alipayPhone(student.parents()),
            styles.text);
        setText(sheet.getRow(blockStart), tail + 2, student.remark(), styles.text);
        for (int column : new int[]{COL_INDEX, COL_STUDENT_NO, COL_STUDENT_NAME,
            COL_FATHER, COL_FATHER_PHONE, COL_MOTHER, COL_MOTHER_PHONE, COL_ALIPAY_PHONE,
            tail + 2}) {
            mergeIfMultiple(sheet, blockStart, blockEnd, column);
        }
        return blockEnd + 1;
    }

    private static void writeItemCells(Styles styles, Row row, List<YearMonth> months,
                                       Map<String, BigDecimal> occurrence, FeeLedgerItemView item,
                                       ItemRef ref, int tail) {
        String itemName = item != null ? item.itemName() : (ref == null ? "" : ref.itemName());
        setText(row, COL_ITEM, itemName, styles.text);
        if (item == null) {
            for (int column = COL_MONTHS; column <= COL_DAILY_RATE; column++) {
                setText(row, column, "", styles.text);
            }
            for (int index = 0; index < months.size(); index++) {
                setMoney(row, FIRST_MONTH_COL + index, null, styles.money);
            }
            setMoney(row, tail, null, styles.money);
            return;
        }
        setQty(row, COL_MONTHS, item.billableMonths(), styles.qty);
        // 收费标准统一写月标准；按天项目的日标准单独占一列，和财务手工表一致
        setMoney(row, COL_STANDARD, item.monthlyStandard(), styles.price);
        setMoney(row, COL_OPENING, item.openingBalance(), styles.money);
        setMoney(row, COL_DEDUCTION, item.otherDeduction(), styles.money);
        setMoney(row, COL_RECEIVABLE, item.receivable(), styles.money);
        setMoney(row, COL_PAID, item.paid(), styles.money);
        setMoney(row, COL_UNPAID, item.unpaid(), styles.money);
        setMoney(row, COL_DAILY_RATE,
            "daily".equals(item.billingMode()) ? item.dailyRate() : null, styles.price);
        BigDecimal itemTotal = BigDecimal.ZERO;
        for (int index = 0; index < months.size(); index++) {
            BigDecimal amount = occurrence.getOrDefault(
                itemMonthKey(item.feeItemId(), months.get(index)), BigDecimal.ZERO);
            setMoney(row, FIRST_MONTH_COL + index, amount, styles.money);
            itemTotal = itemTotal.add(amount);
        }
        setMoney(row, tail, itemTotal, styles.money);
    }

    // ------------------------------------------------------------------ 表尾

    private static void writeFooter(Sheet sheet, Styles styles, List<YearMonth> months,
                                    List<ItemRef> itemRefs, List<StudentBlock> students,
                                    int startRow) {
        int tail = FIRST_MONTH_COL + months.size();
        int rowCursor = startRow;

        // 出勤天数合计：天数用 qty 样式，与学员块出勤行同口径
        Row daysTotal = sheet.createRow(rowCursor++);
        fillRow(daysTotal, tail + 2, styles.bold);
        setText(daysTotal, COL_INDEX, "合计", styles.bold);
        merge(sheet, rowCursor - 1, rowCursor - 1, COL_INDEX, COL_ALIPAY_PHONE);
        setText(daysTotal, COL_ITEM, "出勤天数", styles.bold);
        BigDecimal daysSum = BigDecimal.ZERO;
        for (int index = 0; index < months.size(); index++) {
            BigDecimal monthDays = sumAttendanceDays(students, months.get(index));
            setQty(daysTotal, FIRST_MONTH_COL + index, monthDays, styles.qty);
            daysSum = daysSum.add(monthDays);
        }
        setQty(daysTotal, tail, daysSum, styles.qty);

        for (ItemRef ref : itemRefs) {
            Row row = sheet.createRow(rowCursor++);
            fillRow(row, tail + 2, styles.bold);
            setText(row, COL_ITEM, ref.itemName(), styles.bold);
            BigDecimal itemTotal = BigDecimal.ZERO;
            for (int index = 0; index < months.size(); index++) {
                BigDecimal monthTotal = sumItemMonth(students, ref, months.get(index));
                setMoney(row, FIRST_MONTH_COL + index, monthTotal, styles.money);
                itemTotal = itemTotal.add(monthTotal);
            }
            setMoney(row, tail, itemTotal, styles.money);
        }

        Row total = sheet.createRow(rowCursor);
        fillRow(total, tail + 2, styles.bold);
        setText(total, COL_INDEX, "总计", styles.bold);
        merge(sheet, rowCursor, rowCursor, COL_INDEX, COL_ALIPAY_PHONE);
        setMoney(total, COL_RECEIVABLE, sum(students, StudentBlock::receivable), styles.money);
        setMoney(total, COL_PAID, sum(students, StudentBlock::paid), styles.money);
        setMoney(total, COL_UNPAID, sum(students, StudentBlock::unpaid), styles.money);
        for (int index = 0; index < months.size(); index++) {
            BigDecimal monthTotal = BigDecimal.ZERO;
            for (StudentBlock student : students) {
                monthTotal = monthTotal.add(totalOfMonth(student, months.get(index)));
            }
            setMoney(total, FIRST_MONTH_COL + index, monthTotal, styles.money);
        }
        setMoney(total, tail, sum(students, StudentBlock::totalOccurrence), styles.money);
        setMoney(total, tail + 1, sum(students, StudentBlock::balance), styles.money);
    }

    // ------------------------------------------------------------------ 取值辅助

    private static ParentContact firstByRelation(List<ParentContact> parents, String relation) {
        if (parents == null) {
            return null;
        }
        return parents.stream()
            .filter(parent -> relation.equalsIgnoreCase(parent.relationType()))
            .findFirst()
            .orElse(null);
    }

    /** 支付宝绑定电话只取主联系人维护的号码；主联系人没维护就留空，不拿其他家长的电话顶替。 */
    private static String alipayPhone(List<ParentContact> parents) {
        if (parents == null) {
            return "";
        }
        return parents.stream()
            .filter(ParentContact::primary)
            .map(ParentContact::alipayPhone)
            .filter(phone -> phone != null && !phone.isBlank())
            .findFirst()
            .map(String::trim)
            .orElse("");
    }

    private static String statusLabel(String status) {
        return "settled".equalsIgnoreCase(status) ? "已结清" : "在收";
    }

    private static String itemMonthKey(Long feeItemId, YearMonth month) {
        return feeItemId + "|" + month;
    }

    private static BigDecimal totalOfMonth(StudentBlock student, YearMonth month) {
        BigDecimal total = BigDecimal.ZERO;
        for (FeeMonthlyView row : student.monthly()) {
            if (YearMonth.from(row.billingMonth()).equals(month)) {
                total = total.add(nz(row.occurrenceAmount()));
            }
        }
        return total;
    }

    private static BigDecimal sumAttendanceDays(List<StudentBlock> students, YearMonth month) {
        BigDecimal total = BigDecimal.ZERO;
        for (StudentBlock student : students) {
            for (FeeAttendanceView attendance : student.attendance()) {
                if (YearMonth.from(attendance.billingMonth()).equals(month)) {
                    total = total.add(nz(attendance.attendanceDays()));
                }
            }
        }
        return total;
    }

    private static BigDecimal sumItemMonth(List<StudentBlock> students, ItemRef ref,
                                           YearMonth month) {
        BigDecimal total = BigDecimal.ZERO;
        for (StudentBlock student : students) {
            for (FeeMonthlyView monthly : student.monthly()) {
                if (ref.feeItemId().equals(monthly.feeItemId())
                    && YearMonth.from(monthly.billingMonth()).equals(month)) {
                    total = total.add(nz(monthly.occurrenceAmount()));
                }
            }
        }
        return total;
    }

    private static BigDecimal sum(List<StudentBlock> students,
                                  java.util.function.Function<StudentBlock, BigDecimal> getter) {
        return students.stream().map(getter).map(FeeMatrixCombinedExportBuilder::nz)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    // ------------------------------------------------------------------ 版式辅助

    /**
     * 列宽按「9 号字一屏放下」压过：家长区从四列变五列后仍要一页宽，序号/月数/日标准这类
     * 窄字段再各让 1~2 个字位，金额列只保证 5 位数带千分位不折行。
     */
    private static void setColumnWidths(Sheet sheet, int monthCount) {
        int[] fixed = {5, 13, 9, 9, 12, 9, 12, 14, 11, 8, 10, 10, 10, 10, 10, 10, 8, 8};
        for (int index = 0; index < fixed.length; index++) {
            sheet.setColumnWidth(index, fixed[index] * 256);
        }
        for (int index = 0; index < monthCount; index++) {
            sheet.setColumnWidth(FIRST_MONTH_COL + index, 9 * 256);
        }
        int tail = FIRST_MONTH_COL + monthCount;
        sheet.setColumnWidth(tail, 11 * 256);
        sheet.setColumnWidth(tail + 1, 10 * 256);
        sheet.setColumnWidth(tail + 2, 18 * 256);
    }

    private static void mergeIfMultiple(Sheet sheet, int firstRow, int lastRow, int column) {
        if (lastRow > firstRow) {
            merge(sheet, firstRow, lastRow, column, column);
        }
    }

    private static void merge(Sheet sheet, int firstRow, int lastRow, int firstCol, int lastCol) {
        sheet.addMergedRegion(new CellRangeAddress(firstRow, lastRow, firstCol, lastCol));
    }

    private static void setText(Row row, int column, String value, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellValue(value == null ? "" : value);
        cell.setCellStyle(style);
    }

    private static void fillRow(Row row, int lastColumn, CellStyle style) {
        for (int column = 0; column <= lastColumn; column++) {
            setText(row, column, "", style);
        }
    }

    private static void setMoney(Row row, int column, BigDecimal value, AmountStyle style) {
        Cell cell = row.createCell(column);
        if (value != null) {
            cell.setCellValue(value.doubleValue());
        }
        cell.setCellStyle(style.pick(value));
    }

    private static void setQty(Row row, int column, BigDecimal value, AmountStyle style) {
        Cell cell = row.createCell(column);
        if (value != null) {
            cell.setCellValue(value.doubleValue());
        }
        cell.setCellStyle(style.pick(value));
    }

    /**
     * 成对数值样式：整数走 "#,##0"，避免 Excel 的 "0.####" 在整数后留一个孤零零的小数点（如 "600."）。
     */
    private record AmountStyle(CellStyle decimal, CellStyle integral) {

        private CellStyle pick(BigDecimal value) {
            return value != null && value.stripTrailingZeros().scale() > 0 ? decimal : integral;
        }
    }

    /** 样式在循环外创建一次并复用：逐格 new CellStyle 会撞 xlsx 的 64000 个样式上限。 */
    private static final class Styles {

        private final CellStyle title;
        private final CellStyle header;
        private final CellStyle text;
        private final CellStyle textRight;
        private final CellStyle bold;
        private final AmountStyle money;
        private final AmountStyle price;
        private final AmountStyle qty;

        private Styles(XSSFWorkbook workbook) {
            // 全表 9 号宋体：默认字体同时决定列宽单位，统一后同样字数的列物理宽度更窄；
            // 家长区加一列、月份列又多，靠字体与列宽一起收，才不用删字段也能一屏/一页宽放下
            Font defaultFont = workbook.getFontAt(0);
            defaultFont.setFontName("宋体");
            defaultFont.setFontHeightInPoints((short) 9);

            Font titleFont = workbook.createFont();
            titleFont.setFontName("宋体");
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 14);
            title = workbook.createCellStyle();
            title.setFont(titleFont);
            title.setAlignment(HorizontalAlignment.CENTER);
            title.setVerticalAlignment(VerticalAlignment.CENTER);

            Font headerFont = workbook.createFont();
            headerFont.setFontName("宋体");
            headerFont.setBold(true);
            headerFont.setFontHeightInPoints((short) 9);
            header = bordered(workbook);
            header.setFont(headerFont);
            header.setAlignment(HorizontalAlignment.CENTER);
            header.setVerticalAlignment(VerticalAlignment.CENTER);
            header.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Font dataFont = workbook.createFont();
            dataFont.setFontName("宋体");
            dataFont.setFontHeightInPoints((short) 9);

            text = bordered(workbook);
            text.setFont(dataFont);
            text.setVerticalAlignment(VerticalAlignment.CENTER);
            text.setWrapText(true);

            textRight = bordered(workbook);
            textRight.setFont(dataFont);
            textRight.setAlignment(HorizontalAlignment.RIGHT);
            textRight.setVerticalAlignment(VerticalAlignment.CENTER);

            Font boldFont = workbook.createFont();
            boldFont.setFontName("宋体");
            boldFont.setBold(true);
            boldFont.setFontHeightInPoints((short) 9);
            bold = bordered(workbook);
            bold.setFont(boldFont);
            bold.setVerticalAlignment(VerticalAlignment.CENTER);

            money = amountStyle(workbook, dataFont, "#,##0.####", "#,##0");
            price = amountStyle(workbook, dataFont, "#,##0.######", "#,##0");
            qty = amountStyle(workbook, dataFont, "0.####", "0");
        }

        private static AmountStyle amountStyle(XSSFWorkbook workbook, Font font,
                                               String decimalFormat, String integerFormat) {
            CellStyle decimal = bordered(workbook);
            decimal.setFont(font);
            decimal.setDataFormat(workbook.createDataFormat().getFormat(decimalFormat));
            decimal.setVerticalAlignment(VerticalAlignment.CENTER);
            CellStyle integral = bordered(workbook);
            integral.setFont(font);
            integral.setDataFormat(workbook.createDataFormat().getFormat(integerFormat));
            integral.setVerticalAlignment(VerticalAlignment.CENTER);
            return new AmountStyle(decimal, integral);
        }

        private static CellStyle bordered(XSSFWorkbook workbook) {
            CellStyle style = workbook.createCellStyle();
            style.setBorderTop(BorderStyle.THIN);
            style.setBorderBottom(BorderStyle.THIN);
            style.setBorderLeft(BorderStyle.THIN);
            style.setBorderRight(BorderStyle.THIN);
            return style;
        }
    }
}
