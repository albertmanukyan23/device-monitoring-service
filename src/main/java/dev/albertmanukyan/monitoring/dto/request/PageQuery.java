package dev.albertmanukyan.monitoring.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

// page and size query parameters shared by every list endpoint; results are always sorted by id
public record PageQuery(
		@Min(0) Integer page,
		@Min(1) @Max(100) Integer size) {

	private static final int DEFAULT_PAGE = 0;
	private static final int DEFAULT_SIZE = 20;
	private static final String SORT_PROPERTY = "id";

	public PageQuery {
		page = page == null ? DEFAULT_PAGE : page;
		size = size == null ? DEFAULT_SIZE : size;
	}

	public Pageable toPageable() {
		return PageRequest.of(page, size, Sort.by(SORT_PROPERTY));
	}

}
