package dev.albertmanukyan.monitoring.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Generated;

@Entity
@Getter
@Table(name = "users")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String name;

	private String surname;

	private String email;

	private String passwordHash;

	@Generated
	@Column(insertable = false, updatable = false)
	private Instant createdAt;

	public User(String name, String surname, String email, String passwordHash) {
		this.name = name;
		this.surname = surname;
		this.email = email;
		this.passwordHash = passwordHash;
	}

}
