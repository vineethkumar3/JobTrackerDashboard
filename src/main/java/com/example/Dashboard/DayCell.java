

package com.example.Dashboard;

import java.time.LocalDate;
import java.util.List;

public class DayCell {
    private LocalDate date;
    private boolean inCurrentMonth;
    private List<Submission> submissions;

    public DayCell(LocalDate date, boolean inCurrentMonth, List<Submission> submissions) {
        this.date = date;
        this.inCurrentMonth = inCurrentMonth;
        this.submissions = submissions;
    }

    public LocalDate getDate() {
        return date;
    }

    public boolean isInCurrentMonth() {
        return inCurrentMonth;
    }

    public List<Submission> getSubmissions() {
        return submissions;
    }
}
