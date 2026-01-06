package tn.iteam.usermanagementservice.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.iteam.usermanagementservice.dao.Client;

import java.util.Optional;

public interface ClientRepository extends JpaRepository<Client, Long> {

    Optional<Client> findByEmail(String email);

    Optional<Client> findByUsername(String username);

    Optional<Client> findByCin(String cin);

}
