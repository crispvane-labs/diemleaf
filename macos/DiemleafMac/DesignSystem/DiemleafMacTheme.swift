import SwiftUI

/// High-contrast monochrome Light/Dark design system for Diemleaf macOS:
/// - Four rounded corners on all buttons.
/// - Light Mode when tapped or selected: Black (#000000) background + White (#FFFFFF) text/icon.
/// - Dark Mode when tapped or selected: White (#FFFFFF) background + Black (#000000) text/icon.
/// - Accents reserved strictly for macOS blue Quick Add (+), red Delete, and yellow Pinned star.
public enum DiemleafColors {
    public static let macOSBlueLight = Color(red: 0.0, green: 122.0 / 255.0, blue: 1.0)
    public static let macOSBlueDark = Color(red: 10.0 / 255.0, green: 132.0 / 255.0, blue: 1.0)
    public static let starYellow = Color(red: 1.0, green: 214.0 / 255.0, blue: 10.0 / 255.0)
    public static let deleteRed = Color(red: 1.0, green: 59.0 / 255.0, blue: 48.0 / 255.0)

    public static func surface(_ scheme: ColorScheme) -> Color {
        scheme == .dark ? .black : .white
    }

    public static func onSurface(_ scheme: ColorScheme) -> Color {
        scheme == .dark ? .white : .black
    }

    public static func outline(_ scheme: ColorScheme) -> Color {
        scheme == .dark ? .white : .black
    }

    public static func quickAddBlue(_ scheme: ColorScheme) -> Color {
        scheme == .dark ? macOSBlueDark : macOSBlueLight
    }
}

public struct DiemleafTapButtonStyle: ButtonStyle {
    @Environment(\.colorScheme) private var colorScheme
    public let isSelected: Bool
    public let isDestructive: Bool
    public let cornerRadius: CGFloat

    public init(isSelected: Bool = false, isDestructive: Bool = false, cornerRadius: CGFloat = 10) {
        self.isSelected = isSelected
        self.isDestructive = isDestructive
        self.cornerRadius = cornerRadius
    }

    public func makeBody(configuration: Configuration) -> some View {
        let isActive = isSelected || configuration.isPressed
        let isLight = colorScheme == .light

        let bg: Color = isActive ? (isLight ? .black : .white) : (isLight ? .white : .black)
        let fg: Color = {
            if isActive { return isLight ? .white : .black }
            if isDestructive { return DiemleafColors.deleteRed }
            return isLight ? .black : .white
        }()
        let stroke: Color = isActive ? (isLight ? .white : .black) : (isLight ? .black : .white)

        configuration.label
            .foregroundStyle(fg)
            .fontWeight(isActive ? .bold : .medium)
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
            .frame(minHeight: 36)
            .background(bg, in: RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .stroke(stroke, lineWidth: isActive ? 1.5 : 1)
            )
    }
}

public struct DiemleafQuickAddButtonStyle: ButtonStyle {
    @Environment(\.colorScheme) private var colorScheme

    public init() {}

    public func makeBody(configuration: Configuration) -> some View {
        let isLight = colorScheme == .light
        let bg: Color = configuration.isPressed
            ? (isLight ? .black : .white)
            : DiemleafColors.quickAddBlue(colorScheme)
        let fg: Color = configuration.isPressed
            ? (isLight ? .white : .black)
            : .white

        configuration.label
            .foregroundStyle(fg)
            .frame(minWidth: 160, maxWidth: 240, minHeight: 42)
            .background(bg, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
    }
}
