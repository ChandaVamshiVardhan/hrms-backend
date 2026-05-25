package com.hrms.backend.service;

import com.hrms.backend.event.OvertimeSettledEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class SmsNotificationService {

    private static final Logger logger = LoggerFactory.getLogger(SmsNotificationService.class);

    @EventListener
    public void handleOvertimeSettlement(org.springframework.context.ApplicationEvent event) {
        if (event.getSource() instanceof OvertimeSettledEvent.Payload) {
            OvertimeSettledEvent.Payload payload = (OvertimeSettledEvent.Payload) event.getSource();
            sendOvertimeSettlementSms(payload);
        }
    }

    private void sendOvertimeSettlementSms(OvertimeSettledEvent.Payload payload) {
        try {
            // Simulate SMS sending
            String message = String.format(
                "Your %s overtime of ₹%s (%f hours) has been settled. Reference ID: %d",
                payload.getMonth(),
                payload.getTotalAmount(),
                payload.getTotalOvertimeHours(),
                payload.getWorkerId()
            );

            logger.info("Sending SMS to {} ({}): {}", payload.getWorkerName(), payload.getWorkerPhone(), message);

            // In production, integrate with SMS service like Twilio, AWS SNS, etc.
            // For now, we just log it
            simulateSmsDelivery(payload.getWorkerPhone(), message);

            logger.info("SMS sent successfully to {}", payload.getWorkerPhone());
        } catch (Exception ex) {
            logger.error("Failed to send SMS to {}: {}", payload.getWorkerPhone(), ex.getMessage(), ex);
            // Don't rethrow - SMS failure shouldn't fail the settlement
        }
    }

    private void simulateSmsDelivery(String phoneNumber, String message) {
        // Simulate API call to SMS provider
        if (phoneNumber == null || phoneNumber.isEmpty()) {
            throw new RuntimeException("Invalid phone number");
        }
        // In real implementation: smsProvider.send(phoneNumber, message);
        logger.debug("SMS delivery simulated for {}", phoneNumber);
    }
}
