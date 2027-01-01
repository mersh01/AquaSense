import 'package:flutter/material.dart';
import 'i18n/i18n.dart';

/// Matches apps/web/src/components/layout/brand.tsx
class AquaBrand extends StatelessWidget {
  const AquaBrand({super.key, this.compact = false});
  final bool compact;

  @override
  Widget build(BuildContext context) => Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          const _DropletLogo(),
          const SizedBox(width: 8),
          Text(
            t('public.app.name'),
            style: TextStyle(
              fontSize: compact ? 18 : 21,
              fontWeight: FontWeight.w700,
              letterSpacing: -0.4,
              color: AquaColors.ink,
            ),
          ),
        ],
      );
}

class _DropletLogo extends StatelessWidget {
  const _DropletLogo();

  @override
  Widget build(BuildContext context) => SizedBox(
        width: 32,
        height: 36,
        child: CustomPaint(painter: _DropletPainter()),
      );
}

class _DropletPainter extends CustomPainter {
  @override
  void paint(Canvas canvas, Size size) {
    canvas.save();
    canvas.scale(size.width / 36, size.height / 40);
    void fill(Color color, Path path) {
      canvas.drawPath(path, Paint()..color = color);
    }

    fill(
        const Color(0xff007aa9),
        Path()
          ..moveTo(18, 0)
          ..cubicTo(14, 7, 2, 17, 2, 25)
          ..arcToPoint(const Offset(34, 25),
              radius: const Radius.elliptical(16, 15))
          ..cubicTo(34, 17, 22, 7, 18, 0)
          ..close());
    fill(
        const Color(0xff16cecb),
        Path()
          ..moveTo(2, 25)
          ..quadraticBezierTo(8, 16, 18, 22)
          ..quadraticBezierTo(28, 16, 34, 25)
          ..quadraticBezierTo(36, 39, 22, 41)
          ..quadraticBezierTo(8, 43, 2, 25)
          ..close());
    fill(
        const Color(0xff06476e),
        Path()
          ..moveTo(3, 30)
          ..quadraticBezierTo(9, 22, 19, 27)
          ..quadraticBezierTo(29, 22, 34, 30)
          ..quadraticBezierTo(33, 36, 27, 38)
          ..quadraticBezierTo(12, 40, 3, 30)
          ..close());
    canvas.drawPath(
        Path()
          ..moveTo(2, 26)
          ..quadraticBezierTo(8, 18, 18, 23)
          ..quadraticBezierTo(28, 18, 34, 25),
        Paint()
          ..color = Colors.white
          ..style = PaintingStyle.stroke
          ..strokeWidth = 2.6);
    canvas.restore();
  }

  @override
  bool shouldRepaint(covariant CustomPainter oldDelegate) => false;
}

class AquaColors {
  static const ink = Color(0xff082f4a);
  static const brand = Color(0xff006f9d);
  static const overline = Color(0xff0369a1);
  static const body = Color(0xff475569);
  static const muted = Color(0xff64748b);
}