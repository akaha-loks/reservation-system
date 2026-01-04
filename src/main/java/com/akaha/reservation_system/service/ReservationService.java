package com.akaha.reservation_system.service;

import com.akaha.reservation_system.model.Reservation;
import com.akaha.reservation_system.model.ReservationEntity;
import com.akaha.reservation_system.model.ReservationStatus;
import com.akaha.reservation_system.repository.ReservationRepository;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class ReservationService {

    private static final Logger log = LoggerFactory.getLogger(ReservationService.class);

    private final Map<Long, Reservation> reservationMap;
    private final AtomicLong idCounter;

    private final ReservationRepository repository;

    public ReservationService(ReservationRepository repository) {
        this.repository = repository;
        this.reservationMap = new HashMap<>();
        this.idCounter = new AtomicLong();
    }

    public Reservation getReservationById(Long id) {
        if (!reservationMap.containsKey(id)) {
            throw new NoSuchElementException("Reservation not found");
        }
        return reservationMap.get(id);
    }

    public List<Reservation> findAllReservations() {
        List<ReservationEntity> allEntities = repository.findAll();

        return allEntities.stream()
                .map(it ->
                        new Reservation(
                                it.getId(),
                                it.getUserId(),
                                it.getRoomId(),
                                it.getStartDate(),
                                it.getEndDate(),
                                it.getStatus()
                        )
                ).toList();
    }

    public Reservation createReservation(Reservation reservationToCreate) {
        if (reservationToCreate.id() != null) {
            throw new IllegalArgumentException("Id should be null");
        }
        if (reservationToCreate.status() != null) {
            throw new IllegalArgumentException("Status should be null");
        }
        var newReservation = new Reservation(
                idCounter.incrementAndGet(),
                reservationToCreate.userId(),
                reservationToCreate.roomId(),
                reservationToCreate.startDate(),
                reservationToCreate.endDate(),
                ReservationStatus.PENDING
        );

        reservationMap.put(newReservation.id(), newReservation);
        return newReservation;
    }

    public Reservation updateReservation(Long id, Reservation reservationToUpdate) {
        if (!reservationMap.containsKey(id)) {
            throw new NoSuchElementException("Reservation not found");
        }
        var reservation = reservationMap.get(id);
        if (reservation.status() != ReservationStatus.PENDING) {
            throw new IllegalStateException("Cannot update reservation: status=" + reservation.status());
        }

        var updateReservation = new Reservation(
                reservation.id(),
                reservationToUpdate.userId(),
                reservationToUpdate.roomId(),
                reservationToUpdate.startDate(),
                reservationToUpdate.endDate(),
                ReservationStatus.PENDING
        );
        reservationMap.put(reservation.id(), updateReservation);
        return updateReservation;
    }

    @Transactional
    public void cancelReservation(Long id) {
        if (!reservationMap.containsKey(id)) {
            throw new NoSuchElementException("Reservation not found");
        }
        repository.setStatus(id, ReservationStatus.CANCELLED);
        log.info("Reservation with id {} has been cancelled", id);
    }

    public Reservation approveReservation(long id) {
        if (!reservationMap.containsKey(id)) {
            throw new NoSuchElementException("Reservation not found");
        }
        var reservation = reservationMap.get(id);
        if (reservation.status() != ReservationStatus.PENDING) {
            throw new IllegalStateException("Cannot approve reservation: status=" + reservation.status());
        }
        var isConflict = isReservationConflict(reservation);
        if (isConflict) {
            throw new IllegalStateException("Cannot approve reservation because reservation of conflict");
        }

        var approvedReservation = new Reservation(
                reservation.id(),
                reservation.userId(),
                reservation.roomId(),
                reservation.startDate(),
                reservation.endDate(),
                ReservationStatus.APPROVED
        );
        reservationMap.put(reservation.id(), approvedReservation);
        return approvedReservation;
    }

    private boolean isReservationConflict(Reservation reservation) {
        for (Reservation existingReservation : reservationMap.values()) {
            if(reservation.id().equals(existingReservation.id())) {
                continue;
            }
            if(!reservation.roomId().equals(existingReservation.roomId())) {
                continue;
            }
            if(!existingReservation.status().equals(ReservationStatus.APPROVED)) {
                continue;
            }
            if(reservation.startDate().isBefore(existingReservation.endDate()) && existingReservation.startDate().isBefore(reservation.endDate())) {
                return true;
            }
        }
        return false;
    }

    private int getAge(){
        return LocalDate.now().getYear() - LocalDate.now().getMonthValue();
    }
}
