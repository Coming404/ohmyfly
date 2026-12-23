// 配置编辑器的行号与文本视图。
import UIKit

final class ConfigurationLineNumberView: UIView {
    weak var textView: UITextView?
    private(set) var lineStarts: [Int] = [0]
    private var selectedLineIndex = 0

    override init(frame: CGRect) {
        super.init(frame: frame)
        backgroundColor = .secondarySystemBackground
        isUserInteractionEnabled = false
        isAccessibilityElement = false
        contentMode = .redraw
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    func refresh(text: String, selectedLocation: Int) {
        let source = text as NSString
        var starts = [0]
        if source.length > 0 {
            for index in 0 ..< source.length where source.character(at: index) == 10 {
                starts.append(index + 1)
            }
        }
        lineStarts = starts
        updateSelection(selectedLocation)
    }

    // 只移动选区时复用行首索引，不再扫描整篇配置。
    func updateSelection(_ selectedLocation: Int) {
        selectedLineIndex = lineIndex(containing: selectedLocation)
        setNeedsDisplay()
    }

    override func tintColorDidChange() {
        super.tintColorDidChange()
        setNeedsDisplay()
    }

    override func draw(_ rect: CGRect) {
        guard let textView else { return }
        let layoutManager = textView.layoutManager
        let textContainer = textView.textContainer
        // 行号绘制只请求可见文本片段，滚动时不强制排完整篇文档。

        let visibleRect = CGRect(origin: textView.contentOffset, size: textView.bounds.size)
            .offsetBy(
                dx: -textView.textContainerInset.left,
                dy: -textView.textContainerInset.top
            )
        let glyphRange = layoutManager.glyphRange(
            forBoundingRect: visibleRect,
            in: textContainer
        )
        guard glyphRange.location != NSNotFound else { return }

        var drewLine = false
        layoutManager.enumerateLineFragments(forGlyphRange: glyphRange) {
            [weak self] lineRect, _, _, fragmentGlyphRange, _ in
            guard let self else { return }
            let characterLocation = fragmentGlyphRange.location < layoutManager.numberOfGlyphs
                ? layoutManager.characterIndexForGlyph(at: fragmentGlyphRange.location)
                : max(0, textView.textStorage.length - 1)
            let lineIndex = lineIndex(containing: characterLocation)
            let y = lineRect.minY
                + textView.textContainerInset.top
                - textView.contentOffset.y
            drawLineNumber(lineIndex + 1, selected: lineIndex == selectedLineIndex, y: y)
            drewLine = true
        }

        if !drewLine, lineStarts.count == 1 {
            drawLineNumber(1, selected: true, y: textView.textContainerInset.top)
        }
    }

    private func drawLineNumber(_ number: Int, selected: Bool, y: CGFloat) {
        let font = UIFont.monospacedDigitSystemFont(
            ofSize: 11,
            weight: selected ? .semibold : .regular
        )
        let attributes: [NSAttributedString.Key: Any] = [
            .font: font,
            .foregroundColor: selected ? (tintColor ?? UIColor.systemBlue) : UIColor.tertiaryLabel,
        ]
        let value = String(number) as NSString
        let size = value.size(withAttributes: attributes)
        value.draw(
            at: CGPoint(x: max(4, bounds.width - size.width - 9), y: y),
            withAttributes: attributes
        )
    }

    private func lineIndex(containing location: Int) -> Int {
        var lower = 0
        var upper = lineStarts.count
        while lower < upper {
            let middle = (lower + upper) / 2
            if lineStarts[middle] <= location {
                lower = middle + 1
            } else {
                upper = middle
            }
        }
        return max(0, lower - 1)
    }
}

final class ConfigurationCodeEditorView: UIView {
    let gutterWidth: CGFloat = 46
    let textView: UITextView
    let lineNumberView = ConfigurationLineNumberView()
    private let separator = UIView()

    override init(frame: CGRect) {
        let textStorage = NSTextStorage()
        let layoutManager = NSLayoutManager()
        let textContainer = NSTextContainer(size: CGSize(width: 32_000, height: CGFloat.greatestFiniteMagnitude))
        textContainer.widthTracksTextView = false
        textContainer.lineBreakMode = .byClipping
        textStorage.addLayoutManager(layoutManager)
        layoutManager.addTextContainer(textContainer)
        textView = UITextView(frame: .zero, textContainer: textContainer)
        super.init(frame: frame)
        backgroundColor = .systemBackground
        lineNumberView.textView = textView
        separator.backgroundColor = .separator
        addSubview(lineNumberView)
        addSubview(separator)
        addSubview(textView)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        lineNumberView.frame = CGRect(x: 0, y: 0, width: gutterWidth, height: bounds.height)
        separator.frame = CGRect(x: gutterWidth, y: 0, width: 1 / traitCollection.displayScale, height: bounds.height)
        textView.frame = CGRect(
            x: gutterWidth + separator.frame.width,
            y: 0,
            width: max(0, bounds.width - gutterWidth - separator.frame.width),
            height: bounds.height
        )
    }
}

@MainActor
enum ConfigurationEditorTextViewFactory {
    static func make() -> ConfigurationCodeEditorView {
        let editor = ConfigurationCodeEditorView()
        let textView = editor.textView
        textView.isEditable = true
        textView.isSelectable = true
        textView.font = baseFont()
        textView.textColor = .label
        textView.isScrollEnabled = true
        textView.alwaysBounceVertical = true
        textView.alwaysBounceHorizontal = true
        textView.keyboardDismissMode = .interactive
        textView.backgroundColor = .systemBackground
        textView.contentInsetAdjustmentBehavior = .never
        textView.textContainerInset = UIEdgeInsets(top: 14, left: 12, bottom: 24, right: 18)
        textView.textContainer.lineFragmentPadding = 0
        textView.textContainer.widthTracksTextView = false
        textView.textContainer.lineBreakMode = .byClipping
        textView.layoutManager.allowsNonContiguousLayout = true
        textView.adjustsFontForContentSizeCategory = true
        textView.autocorrectionType = .no
        textView.autocapitalizationType = .none
        textView.smartDashesType = .no
        textView.smartQuotesType = .no
        textView.spellCheckingType = .no
        textView.accessibilityLabel = String(localized: "规则配置文本")
        textView.accessibilityIdentifier = "rule-scheme-configuration-editor"
        return editor
    }

    static func render(
        _ text: String,
        spans: [ConfigurationSyntaxHighlighter.Span]? = nil,
        in editor: ConfigurationCodeEditorView
    ) {
        let textView = editor.textView
        let selectedRange = textView.selectedRange
        let contentOffset = textView.contentOffset
        let font = baseFont()
        let highlighted = ConfigurationSyntaxHighlighter.attributedString(
            for: text,
            spans: spans ?? ConfigurationSyntaxHighlighter.spans(in: text),
            baseFont: font
        )
        // 只替换高亮属性；保持文本、系统撤销历史和查找状态不变。
        let storage = textView.textStorage
        storage.beginEditing()
        highlighted.enumerateAttributes(in: NSRange(location: 0, length: highlighted.length)) { attrs, range, _ in
            storage.setAttributes(attrs, range: range)
        }
        storage.endEditing()
        textView.typingAttributes = [
            .font: font,
            .foregroundColor: UIColor.label,
        ]
        textView.selectedRange = NSRange(
            location: min(selectedRange.location, textView.textStorage.length),
            length: min(
                selectedRange.length,
                max(0, textView.textStorage.length - min(selectedRange.location, textView.textStorage.length))
            )
        )
        textView.setContentOffset(contentOffset, animated: false)
        editor.lineNumberView.refresh(
            text: text,
            selectedLocation: textView.selectedRange.location
        )
    }

    private static func baseFont() -> UIFont {
        UIFontMetrics(forTextStyle: .body).scaledFont(
            for: UIFont.monospacedSystemFont(ofSize: 13, weight: .regular)
        )
    }
}
