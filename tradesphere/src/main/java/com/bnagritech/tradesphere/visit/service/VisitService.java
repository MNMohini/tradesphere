package com.bnagritech.tradesphere.visit.service;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.visit.dto.AddTrackPointsRequest;
import com.bnagritech.tradesphere.visit.dto.CancelVisitRequest;
import com.bnagritech.tradesphere.visit.dto.CheckInRequest;
import com.bnagritech.tradesphere.visit.dto.CheckOutRequest;
import com.bnagritech.tradesphere.visit.dto.EndVisitRequest;
import com.bnagritech.tradesphere.visit.dto.PlanVisitsRequest;
import com.bnagritech.tradesphere.visit.dto.PlanVisitsResponse;
import com.bnagritech.tradesphere.visit.dto.VisitResponse;
import com.bnagritech.tradesphere.visit.dto.VisitSearchRequest;
import com.bnagritech.tradesphere.visit.dto.VisitSummaryResponse;
import com.bnagritech.tradesphere.visit.dto.VisitorAttendancePageResponse;
import com.bnagritech.tradesphere.visit.dto.VisitorAttendanceSearchRequest;

import java.util.List;
import java.time.LocalDate;

public interface VisitService {

    PlanVisitsResponse planVisits(PlanVisitsRequest request, User currentUser);

    List<String> getReservedOutletCodes(String beatId, LocalDate visitDay, User currentUser);

    VisitResponse checkIn(CheckInRequest request, User currentUser);

    VisitResponse checkOut(String visitId, CheckOutRequest request, User currentUser);

    VisitResponse endVisit(String visitId, EndVisitRequest request, User currentUser);

    VisitResponse addTrackPoints(String visitId, AddTrackPointsRequest request, User currentUser);

    VisitResponse cancelVisit(String visitId, CancelVisitRequest request, User currentUser);

    VisitResponse getVisitById(String visitId, User currentUser);

    List<VisitSummaryResponse> searchVisits(VisitSearchRequest request, User currentUser);

    VisitorAttendancePageResponse getVisitorAttendance(VisitorAttendanceSearchRequest request, User currentUser);

    List<VisitSummaryResponse> getMyTodayVisits(User currentUser);

    List<VisitSummaryResponse> getActiveVisits(User currentUser);

    /** Nightly job. Returns how many visits were changed. */
    int markOverduePlannedVisitsAsMissed();
}
