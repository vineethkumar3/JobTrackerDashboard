package com.example.Dashboard;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.*;
import java.util.stream.Collectors;
import java.util.HashMap;
import java.util.Map;
@Controller
public class DashboardController {

    private final SubmissionRepository submissionRepository;
    private final GoogleSheetsSubmissionService sheetsService;

    public DashboardController(SubmissionRepository submissionRepository,
                               GoogleSheetsSubmissionService sheetsService) {
        this.submissionRepository = submissionRepository;
        this.sheetsService = sheetsService;
    }

    // MAIN DASHBOARD - now data comes from Google Sheets
    @GetMapping("/")
    public String dashboard(@RequestParam(value = "month", required = false) String monthParam,
                            Model model) {

        YearMonth yearMonth;
        if (monthParam != null && !monthParam.isBlank()) {
            yearMonth = YearMonth.parse(monthParam); // format: yyyy-MM
        } else {
            yearMonth = YearMonth.now();
        }

        LocalDate firstOfMonth = yearMonth.atDay(1);
        LocalDate lastOfMonth = yearMonth.atEndOfMonth();

        // Get ALL submissions from Google Sheets
        List<Submission> all = sheetsService.getAllSubmissions();

        // Filter just this month
        List<Submission> submissions = all.stream()
                .filter(s -> s.getDate() != null)
                .filter(s -> !s.getDate().isBefore(firstOfMonth)
                          && !s.getDate().isAfter(lastOfMonth))
                .toList();

        Map<LocalDate, List<Submission>> submissionsByDate = submissions.stream()
                .collect(Collectors.groupingBy(Submission::getDate));

        // Build calendar grid: 6 weeks, Sunday-start
        LocalDate gridStart = firstOfMonth.minusDays(firstOfMonth.getDayOfWeek().getValue() % 7);
        List<DayCell> cells = new ArrayList<>();
        for (int i = 0; i < 42; i++) { // 6 * 7
            LocalDate date = gridStart.plusDays(i);
            boolean inCurrentMonth = date.getMonth().equals(yearMonth.getMonth())
                    && date.getYear() == yearMonth.getYear();
            List<Submission> daySubs = submissionsByDate.getOrDefault(date, Collections.emptyList());
            cells.add(new DayCell(date, inCurrentMonth, daySubs));
        }

        YearMonth prevMonth = yearMonth.minusMonths(1);
        YearMonth nextMonth = yearMonth.plusMonths(1);

        String monthLabel = yearMonth.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH)
                + " " + yearMonth.getYear();

        model.addAttribute("cells", cells);
        model.addAttribute("currentMonth", yearMonth.toString()); // yyyy-MM
        model.addAttribute("currentMonthLabel", monthLabel);
        model.addAttribute("prevMonth", prevMonth.toString());
        model.addAttribute("nextMonth", nextMonth.toString());


// inside the method:
Map<String, String> statusColors = new HashMap<>();
statusColors.put("Screening", "#d4b100");       // yellow
statusColors.put("Submitted", "#22c55e");       // green
statusColors.put("Interview - L1", "#a855f7");  // purple
statusColors.put("Interview-L1", "#a855f7");    // (no space version)
statusColors.put("Interview - L2", "#2563eb");  // blue
statusColors.put("Interview-L2", "#2563eb");    // (no space version)
statusColors.put("Client Round", "#22d3ee");    // teal
statusColors.put("Offer Letter", "#92400e");    // brown

model.addAttribute("statusColors", statusColors);

        return "dashboard";
    }

    // SHOW FORM (new or edit) - still uses DB for now
    @GetMapping("/form")
public String showForm(@RequestParam(value = "id", required = false) Long id,
                       @RequestParam(value = "date", required = false) String dateParam,
                       Model model) {
    Submission submission;
    if (id != null) {
        // load from Google Sheets by synthetic row id
        submission = sheetsService.getSubmissionByRowId(id);
        if (submission == null) {
            submission = new Submission();
        }
    } else {
        submission = new Submission();
        if (dateParam != null && !dateParam.isBlank()) {
            submission.setDate(LocalDate.parse(dateParam));
        } else {
            submission.setDate(LocalDate.now());
        }
    }
    model.addAttribute("submission", submission);
    return "form";
}


    // HANDLE FORM SUBMIT - still saves to DB
    @PostMapping("/form")
    public String submitForm(@ModelAttribute("submission") Submission submission,
                             RedirectAttributes redirectAttributes) {
        submissionRepository.save(submission);
        redirectAttributes.addFlashAttribute("message", "Saved successfully!");

        LocalDate date = submission.getDate() != null ? submission.getDate() : LocalDate.now();
        YearMonth ym = YearMonth.from(date);
        return "redirect:/?month=" + ym.toString();
    }
@ModelAttribute("statusColors")
public Map<String, String> statusColors() {
    Map<String, String> map = new HashMap<>();
    map.put("Screening", "status-screening");
    map.put("Submitted", "status-submitted");
    map.put("Interview - L1", "status-int-l1");
    map.put("Interview-L1", "status-int-l1"); // both variations
    map.put("Interview-L2", "status-int-l2");
    map.put("Client Round", "status-client-round");
    map.put("Offer Letter", "status-offer-letter");
    return map;
}

    // STATS DASHBOARD - reads from Google Sheets
    @GetMapping("/stats")
    public String stats(Model model) {

        List<Submission> all = sheetsService.getAllSubmissions();

        // ---------- 1) WEEKLY PER-DAY COUNTS (Mon–Fri of current week) ----------
        LocalDate today = LocalDate.now();

        LocalDate weekStart = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(
                java.time.DayOfWeek.MONDAY));
        LocalDate weekEnd = weekStart.plusDays(4);

        Map<LocalDate, Long> countsByDate = all.stream()
                .filter(s -> s.getDate() != null)
                .filter(s -> !s.getDate().isBefore(weekStart) && !s.getDate().isAfter(weekEnd))
                .collect(Collectors.groupingBy(
                        Submission::getDate,
                        Collectors.counting()
                ));

        List<LocalDate> weekDays = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            weekDays.add(weekStart.plusDays(i));
        }

        List<String> dateLabels = weekDays.stream()
                .map(LocalDate::toString)
                .toList();

        List<Long> dateCounts = weekDays.stream()
                .map(d -> countsByDate.getOrDefault(d, 0L))
                .toList();

        // ---------- 2) PER-VENDOR COUNTS ----------
        Map<String, Long> countsByVendor = all.stream()
                .collect(Collectors.groupingBy(
                        s -> {
                            String v = s.getVendorCompany();
                            return (v == null || v.isBlank()) ? "Unknown" : v;
                        },
                        LinkedHashMap::new,
                        Collectors.counting()
                ));

        List<String> vendorLabels = new ArrayList<>(countsByVendor.keySet());
        List<Long> vendorCounts = new ArrayList<>(countsByVendor.values());

        model.addAttribute("dateLabels", dateLabels);
        model.addAttribute("dateCounts", dateCounts);
        model.addAttribute("vendorLabels", vendorLabels);
        model.addAttribute("vendorCounts", vendorCounts);

        return "stats";
    }
}
