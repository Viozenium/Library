package com.library.model.dto;

import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Builder
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class UserDtoIn {
	
	// null = campo non modificato; se presente non può essere vuoto
	private static final String NON_VUOTO = "(?s).*\\S.*";

	@Pattern(regexp = NON_VUOTO, message = "il nome non può essere vuoto")
	private String name;
	@Pattern(regexp = NON_VUOTO, message = "il cognome non può essere vuoto")
	private String surname;
	@Pattern(regexp = NON_VUOTO, message = "l'email non può essere vuota")
	private String email;

}
