package com.adwan.connect.core.network

import com.adwan.connect.domain.model.CallConnectionState
import com.adwan.connect.domain.model.ConnectionRoute

/**
 * Pure connection state machine and ICE active candidate route classifier.
 */
object CallConnectionManager {

    data class RouteClassification(
        val route: ConnectionRoute,
        val isTurnRelayed: Boolean,
        val label: String
    )

    fun classifyCandidateTypes(
        localCandidateType: String?,
        remoteCandidateType: String?
    ): RouteClassification {
        val local = localCandidateType?.trim()?.lowercase().orEmpty()
        val remote = remoteCandidateType?.trim()?.lowercase().orEmpty()

        return when {
            local == "relay" || remote == "relay" -> RouteClassification(
                route = ConnectionRoute.INTERNET_RELAY,
                isTurnRelayed = true,
                label = "TURN Relay"
            )
            local == "srflx" || remote == "srflx" || local == "prflx" || remote == "prflx" -> RouteClassification(
                route = ConnectionRoute.INTERNET_RELAY,
                isTurnRelayed = false,
                label = "Internet P2P (STUN)"
            )
            else -> RouteClassification(
                route = ConnectionRoute.LAN_LOCAL,
                isTurnRelayed = false,
                label = "Local LAN Direct"
            )
        }
    }

    fun mapIceConnectionState(
        iceStateName: String,
        isTurnRelayed: Boolean,
        hadConnectedOnce: Boolean
    ): CallConnectionState {
        return when (iceStateName.uppercase()) {
            "NEW" -> CallConnectionState.CONNECTING
            "CHECKING" -> if (hadConnectedOnce) CallConnectionState.RECONNECTING else CallConnectionState.CONNECTING
            "CONNECTED", "COMPLETED" -> if (isTurnRelayed) CallConnectionState.USING_TURN_RELAY else CallConnectionState.CONNECTED
            "DISCONNECTED" -> CallConnectionState.RECONNECTING
            "FAILED" -> CallConnectionState.CONNECTION_FAILED
            "CLOSED" -> CallConnectionState.CALL_ENDED
            else -> CallConnectionState.CONNECTING
        }
    }
}
