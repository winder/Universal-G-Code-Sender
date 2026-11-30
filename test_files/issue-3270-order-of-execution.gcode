(Issue #3270: modal codes must take effect before motion on the same line)
(Draws four 25.4 mm / 1 inch squares in a row, 40 mm apart.)
(With correct GRBL/LinuxCNC order of execution all four squares are identical.)
(If modal codes are applied after the motion, cases 1-3 come out distorted.)

(--- Reference: modal codes before the motion word ---)
G21 G90 G17
G0 Z1
G0 X0 Y0
G1 Z0 F100
G1 X25.4
G1 Y25.4
G1 X0
G1 Y0
G0 Z1

(--- Case 1: G20 after the motion word ---)
(Square from X40 mm = 1.5748 in to X65.4 mm = 2.5748 in)
(Wrong order: X2.5748 is read as mm, the first edge goes backwards to X2.6 mm)
G0 X40 Y0
G1 Z0 F100
G1 X2.5748 G20 F10
G1 Y1
G1 X1.5748
G1 Y0
G21
G0 Z1

(--- Case 2: G91 after the motion word ---)
(Incremental -25.4 from X105.4 to X80)
(Wrong order: absolute move to X-25.4, the square lands left of the origin)
G90
G0 X105.4 Y0
G1 Z0 F100
G1 X-25.4 G91 F100
G1 Y25.4
G1 X25.4
G1 Y-25.4
G90
G0 Z1

(--- Case 3: G90 after the motion word ---)
(Absolute move from X120 to X145.4)
(Wrong order: incremental +145.4 to X265.4, producing a wide rectangle)
G0 X120 Y0
G91
G1 Z-1 F100
G1 X145.4 G90 F100
G1 Y25.4
G1 X120
G1 Y0
G0 Z1
M2
