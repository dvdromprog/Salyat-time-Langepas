using UnityEngine;

namespace SafaPlus
{
    /// <summary>
    /// 3D Qibla Compass controller for Unity (Android & iOS).
    /// Attach to a parent 3D Compass root, assign the rotating Dial Ring and 3D Needle transforms.
    /// </summary>
    public class Compass3DController : MonoBehaviour
    {
        [Header("3D Scene References")]
        [SerializeField] private Transform compassRing3D;
        [SerializeField] private Transform qiblaNeedle3D;
        [SerializeField] private Renderer needleAccentRenderer;

        [Header("Colors & Smoothing")]
        [SerializeField] private Color defaultGoldColor = new Color(0.89f, 0.72f, 0.34f);
        [SerializeField] private Color alignedEmeraldColor = new Color(0.18f, 0.62f, 0.46f);
        [SerializeField] private float rotationSmoothSpeed = 6f;

        private float _qiblaBearingDegrees;
        private float _currentHeading;
        private float _currentTiltX = 20f;
        private float _currentTiltZ;

        public bool IsSensorReady { get; private set; }
        public bool IsAlignedWithQibla { get; private set; }
        public float CurrentHeading => _currentHeading;
        public float QiblaBearing => _qiblaBearingDegrees;

        private void Start()
        {
            Input.compass.enabled = true;
            Input.gyro.enabled = true;
        }

        public void SetLocation(double latitude, double longitude)
        {
            var info = PrayerCalculator.CalculateQibla(latitude, longitude);
            _qiblaBearingDegrees = (float)info.BearingDegrees;
        }

        private void Update()
        {
            IsSensorReady = Input.compass.enabled && Input.compass.timestamp > 0;
            float targetHeading = IsSensorReady ? Input.compass.trueHeading : 0f;
            _currentHeading = Mathf.LerpAngle(_currentHeading, targetHeading, Time.deltaTime * rotationSmoothSpeed);

            // Subtle 3D perspective tilt from device accelerometer
            Vector3 accel = Input.acceleration;
            float targetTiltX = Mathf.Clamp(20f + accel.y * 25f, -35f, 45f);
            float targetTiltZ = Mathf.Clamp(-accel.x * 20f, -25f, 25f);
            _currentTiltX = Mathf.Lerp(_currentTiltX, targetTiltX, Time.deltaTime * rotationSmoothSpeed);
            _currentTiltZ = Mathf.Lerp(_currentTiltZ, targetTiltZ, Time.deltaTime * rotationSmoothSpeed);

            transform.localRotation = Quaternion.Euler(_currentTiltX, 0f, _currentTiltZ);

            if (compassRing3D != null)
            {
                compassRing3D.localRotation = Quaternion.Slerp(
                    compassRing3D.localRotation,
                    Quaternion.Euler(0f, -_currentHeading, 0f),
                    Time.deltaTime * rotationSmoothSpeed
                );
            }

            if (qiblaNeedle3D != null)
            {
                float needleAngle = _qiblaBearingDegrees - _currentHeading;
                qiblaNeedle3D.localRotation = Quaternion.Slerp(
                    qiblaNeedle3D.localRotation,
                    Quaternion.Euler(0f, needleAngle, 0f),
                    Time.deltaTime * rotationSmoothSpeed
                );
            }

            float delta = Mathf.Abs(Mathf.DeltaAngle(_currentHeading, _qiblaBearingDegrees));
            IsAlignedWithQibla = IsSensorReady && delta <= 5f;

            if (needleAccentRenderer != null && needleAccentRenderer.material != null)
            {
                needleAccentRenderer.material.color = IsAlignedWithQibla ? alignedEmeraldColor : defaultGoldColor;
            }
        }
    }
}
