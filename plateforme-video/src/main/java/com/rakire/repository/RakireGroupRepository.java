package com.rakire.repository;

import com.rakire.domain.rakire.RakireGroup;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RakireGroupRepository extends JpaRepository<RakireGroup, Integer> {

    /** Le couple (nom, pays) est unique en base : un groupe n'existe qu'une fois. */
    java.util.Optional<RakireGroup> findByNameAndCountryCode(String name, String countryCode);
}
