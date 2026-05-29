/**
 * FaceRecognition.js
 * React Native JavaScript interface for offline face recognition
 *
 * Usage:
 *   import FaceRecognition from './FaceRecognition';
 *   await FaceRecognition.enroll('EMP001', base64Image);
 *   const result = await FaceRecognition.verify(base64Image);
 */

import { NativeModules, Platform } from 'react-native';

const { FaceRecognition: NativeFaceRecognition } = NativeModules;

if (!NativeFaceRecognition) {
  console.warn(
    'FaceRecognition native module not found. ' +
    'Make sure FaceRecognitionPackage is registered in MainApplication.java'
  );
}

const FaceRecognition = {
  /**
   * Enroll a new user's face into local database
   * @param {string} userId - Unique employee/user ID
   * @param {string} base64Image - Base64 encoded JPEG image
   * @returns {Promise<string>} - Success message
   */
  enroll: (userId, base64Image) => {
    return NativeFaceRecognition.enrollFace(userId, base64Image);
  },

  /**
   * Verify a face against all enrolled users
   * @param {string} base64Image - Base64 encoded JPEG image
   * @returns {Promise<{userId, confidence, matched, processingTimeMs}>}
   */
  verify: (base64Image) => {
    return NativeFaceRecognition.verifyFace(base64Image);
  },

  /**
   * Check liveness on a sequence of camera frames
   * @param {string[]} base64Frames - Array of base64 frames (min 5)
   * @returns {Promise<boolean>} - true if live person detected
   */
  checkLiveness: (base64Frames) => {
    return NativeFaceRecognition.checkLiveness(base64Frames);
  },

  /**
   * Purge synced attendance records from local DB
   * @returns {Promise<string>} - Success message
   */
  purgeAttendance: () => {
    return NativeFaceRecognition.purgeAttendance();
  },
};

export default FaceRecognition;


// ─── EXAMPLE USAGE ────────────────────────────────────────────────────────────

/**
 * Complete attendance flow example:
 *
 * import { Camera } from 'react-native-camera';
 * import FaceRecognition from './FaceRecognition';
 * import AWSyncManager from './AWSyncManager';
 *
 * async function markAttendance(cameraRef) {
 *   // Step 1: Capture 8 frames for liveness check
 *   const frames = await captureMultipleFrames(cameraRef, 8);
 *   const isLive = await FaceRecognition.checkLiveness(frames);
 *
 *   if (!isLive) {
 *     Alert.alert('Liveness Failed', 'Please blink or turn your head slightly');
 *     return;
 *   }
 *
 *   // Step 2: Capture single frame for identity verification
 *   const photo = await cameraRef.takePictureAsync({ base64: true, quality: 0.8 });
 *   const result = await FaceRecognition.verify(photo.base64);
 *
 *   if (result.matched) {
 *     console.log(`✅ Attendance marked for ${result.userId}`);
 *     console.log(`   Confidence: ${(result.confidence * 100).toFixed(1)}%`);
 *     console.log(`   Time: ${result.processingTimeMs}ms`);
 *     // Sync to AWS when online (auto-purges after success)
 *     AWSyncManager.syncIfConnected();
 *   } else {
 *     Alert.alert('Not Recognized', 'Face not found in database');
 *   }
 * }
 */
