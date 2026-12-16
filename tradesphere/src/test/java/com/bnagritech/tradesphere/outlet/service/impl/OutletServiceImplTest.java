package com.bnagritech.tradesphere.outlet.service.impl;

import com.bnagritech.tradesphere.common.util.SequenceGenerator;
import com.bnagritech.tradesphere.outlet.model.Outlet;
import com.bnagritech.tradesphere.outlet.repository.OutletRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@ExtendWith(MockitoExtension.class)
class OutletServiceImplTest {

    @Mock
    private OutletRepository outletRepository;

    @Mock
    private SequenceGenerator sequenceGenerator;

    @InjectMocks
    private OutletServiceImpl outletService;

    @Test
    void assignOutletsToBeatSetsBeatIdOnOutletsNotAlreadyInThatBeat() {
        Outlet notLinked = Outlet.builder().id("id-1").outletCode("OUT-000001").build();
        Outlet linkedElsewhere = Outlet.builder().id("id-2").outletCode("OUT-000002").beatId("BEAT-OLD").build();
        Outlet alreadyInBeat = Outlet.builder().id("id-3").outletCode("OUT-000003").beatId("BEAT-9").build();
        when(outletRepository.findByIdInOrOutletCodeIn(
                List.of("id-1", "OUT-000002", "id-3"), List.of("id-1", "OUT-000002", "id-3")))
                .thenReturn(List.of(notLinked, linkedElsewhere, alreadyInBeat));

        outletService.assignOutletsToBeat("BEAT-9", List.of("id-1", "OUT-000002", "id-3"));

        assertEquals("BEAT-9", notLinked.getBeatId());
        assertEquals("BEAT-9", linkedElsewhere.getBeatId());
        assertEquals("BEAT-9", alreadyInBeat.getBeatId());
        verify(outletRepository).saveAll(List.of(notLinked, linkedElsewhere));
    }

    @Test
    void releaseOutletsFromBeatClearsOnlyOutletsStillPointingAtThatBeat() {
        Outlet stillInBeat = Outlet.builder().id("id-1").outletCode("OUT-000001").beatId("BEAT-7").build();
        Outlet movedToOtherBeat = Outlet.builder().id("id-2").outletCode("OUT-000002").beatId("BEAT-9").build();
        when(outletRepository.findByIdInOrOutletCodeIn(List.of("id-1", "id-2"), List.of("id-1", "id-2")))
                .thenReturn(List.of(stillInBeat, movedToOtherBeat));

        outletService.releaseOutletsFromBeat("BEAT-7", List.of("id-1", "id-2"));

        assertNull(stillInBeat.getBeatId());
        assertEquals("BEAT-9", movedToOtherBeat.getBeatId());
        verify(outletRepository).saveAll(List.of(stillInBeat));
    }

    @Test
    void emptyOutletListDoesNotTouchOutletsAtAll() {
        outletService.assignOutletsToBeat("BEAT-7", List.of());
        outletService.releaseOutletsFromBeat("BEAT-7", null);
        outletService.assignOutletsToBeat(null, List.of("id-1"));

        verifyNoInteractions(outletRepository);
        verify(outletRepository, never()).saveAll(any());
    }
}
