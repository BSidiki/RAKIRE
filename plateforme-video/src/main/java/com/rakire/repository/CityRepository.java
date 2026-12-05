package com.rakire.repository;

import com.rakire.domain.common.City;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CityRepository extends JpaRepository<City, Integer> {

    List<City> findByCountryCodeOrderByNameAsc(String countryCode);
}
