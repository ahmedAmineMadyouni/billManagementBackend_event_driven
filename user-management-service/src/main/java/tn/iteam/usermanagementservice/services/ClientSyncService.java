package tn.iteam.usermanagementservice.services;

import tn.iteam.usermanagementservice.dao.Client;

/**
 * Service to sync clients with External Provider Simulator
 * When a client is created in user-management-service,
 * they must be synced to the simulator to enable bill generation
 */
public interface ClientSyncService {

    void syncClientToSimulator(Client client);

    void updateClientInSimulator(Client client);

    boolean isSimulatorAvailable();
}
