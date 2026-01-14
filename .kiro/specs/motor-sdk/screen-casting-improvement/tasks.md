# Implementation Plan

- [x] 1. Create CastingStateManager component





  - Create CastingStateManager class with state management logic
  - Implement listener registration and notification mechanism
  - Implement thread-safe state updates
  - _Requirements: 5.1, 5.2, 5.3, 5.4_

- [x] 2. Update MainActivity to support casting state management




  - Initialize CastingStateManager instance
  - Add method to get CastingStateManager instance
  - Add method to switch to navigation tab programmatically
  - _Requirements: 5.1, 5.2_



- [ ] 3. Update LinkFragment UI layout
  - Add casting control card view to fragment_link.xml
  - Add casting status container (icon, text, duration)
  - Add start/stop casting button with proper styling



  - Add casting icon drawable resources
  - _Requirements: 1.1, 1.2, 1.3_

- [ ] 4. Implement casting control logic in LinkFragment
  - Add CastingStateListener implementation
  - Implement updateCastingButton() method
  - Implement startScreenCasting() method with permission handling
  - Implement stopScreenCasting() method
  - Implement onCastingStateChanged() callback
  - Handle screen capture permission request and result
  - _Requirements: 1.1, 1.2, 1.4, 2.1, 2.2, 2.3, 4.1, 4.2, 4.3_

- [ ] 5. Update NavigationFragment to listen to casting state
  - Add CastingStateListener implementation
  - Implement onCastingStarted() callback
  - Implement onCastingStopped() callback
  - Implement pauseMapUpdates() and resumeMapUpdates() methods
  - _Requirements: 5.2, 5.3, 5.4, 4.4_

- [ ] 6. Implement casting status display
  - Update status card to show casting status
  - Implement casting icon animation (rotation during casting)
  - Implement duration timer display (MM:SS format)
  - Update status text and icon based on casting state
  - _Requirements: 3.1, 3.2, 3.3, 3.4_

- [ ] 7. Implement automatic navigation switch
  - Add switchToNavigationTab() method in MainActivity
  - Call switchToNavigationTab() when casting starts successfully
  - Ensure smooth transition animation
  - _Requirements: 2.2_

- [ ] 8. Implement error handling
  - Handle casting start failure scenarios
  - Handle casting interruption during session
  - Implement state recovery in Fragment onResume()
  - Prevent duplicate casting start requests
  - _Requirements: 2.3, 3.3_

- [ ] 9. Add casting duration monitoring
  - Implement duration timer that updates every second
  - Display duration in MM:SS format
  - Stop timer when casting stops
  - _Requirements: 3.1_

- [ ] 10. Write unit tests for CastingStateManager
  - Test state update notifications
  - Test listener registration and unregistration
  - Test concurrent state updates
  - _Requirements: 5.1, 5.2, 5.3, 5.4_

- [ ] 11. Write integration tests for casting flow
  - Test complete casting flow: connect → cast → verify navigation switch
  - Test Fragment switching during casting
  - Test error scenarios and recovery
  - _Requirements: 1.1, 2.1, 2.2, 3.1, 5.1_

- [ ] 12. Write UI tests for button states
  - Test button visibility based on connection state
  - Test button text changes based on casting state
  - Test status display updates
  - _Requirements: 1.1, 1.2, 1.3, 3.1, 3.2_

- [ ] 13. Checkpoint - Ensure all tests pass
  - Ensure all tests pass, ask the user if questions arise.
