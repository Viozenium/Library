package com.library.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.library.model.dto.StatisticheDto;
import com.library.model.service.StatsServ;

import io.swagger.v3.oas.annotations.Operation;

@RestController
@RequestMapping("/api/stats")
public class StatsController {

	@Autowired
	private StatsServ stats;

	@Operation(summary = "Statistiche", description = "Totali, prezzi e classifiche dei libri, totali degli utenti")
	@GetMapping
	public StatisticheDto getStats() {

		return stats.getStats();
	}

}
