package com.library.model.service;

import org.springframework.data.domain.Page;

import com.library.model.dto.StoricoDto;
import com.library.model.entity.AzioneUtente;
import com.library.model.entity.User;

public interface HistoryServImpl {

	public void registerEvent(User user, AzioneUtente action);

	public void registerChange(User user, AzioneUtente action, String oldValue, String newValue);

	public void registerBook(User user, AzioneUtente action, String title, String isbn, User other);

	public Page<StoricoDto> findHistory(User user, int page, int size);

}
