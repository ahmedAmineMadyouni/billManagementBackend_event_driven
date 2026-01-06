package tn.iteam.usermanagementservice.security;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import tn.iteam.usermanagementservice.dao.Client;
import tn.iteam.usermanagementservice.dao.User;
import tn.iteam.usermanagementservice.repositories.ClientRepository;
import tn.iteam.usermanagementservice.repositories.UserRepository;

import java.util.Optional;

@Service
public class CustomUserDetailsService implements UserDetailsService {
    private final UserRepository userRepository;
    private final ClientRepository clientRepository;

    public CustomUserDetailsService(UserRepository userRepository, ClientRepository clientRepository) {
        this.userRepository = userRepository;
        this.clientRepository = clientRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String identifier) throws UsernameNotFoundException {

        Optional<User> admin = userRepository.findByUsername(identifier);
        if (admin.isPresent()) {
            return admin.get();
        }
        // Try client by username or email
        Optional<Client> clientByUsername = clientRepository.findByUsername(identifier);
        if (clientByUsername.isPresent()) {
            return clientByUsername.get();
        }
//        Optional<Client> clientByEmail = clientRepository.findByEmail(identifier);
//        if (clientByEmail.isPresent()) {
//            return clientByEmail.get();
//        }
        throw new UsernameNotFoundException("User not found with identifier: " + identifier);
    }
}
