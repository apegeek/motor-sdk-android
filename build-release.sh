#!/bin/bash

# Motor SDK Release Build Script
# This script builds the release AAR files for Sender SDK and Receiver SDK

set -e

echo "========================================="
echo "Motor SDK Release Build Script"
echo "Version: 1.0.0"
echo "Date: $(date +%Y-%m-%d)"
echo "========================================="
echo ""

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m' # No Color

# Configuration
VERSION="1.0.0"
OUTPUT_DIR="release"
SENDER_SDK_MODULE="sender-sdk"
RECEIVER_SDK_MODULE="receiver-sdk"
DEMO_APP_MODULE="demo-app"

# Create output directory
echo -e "${YELLOW}Creating output directory...${NC}"
mkdir -p "$OUTPUT_DIR"
echo -e "${GREEN}✓ Output directory created: $OUTPUT_DIR${NC}"
echo ""

# Clean previous builds
echo -e "${YELLOW}Cleaning previous builds...${NC}"
./gradlew clean
echo -e "${GREEN}✓ Clean completed${NC}"
echo ""

# Build Sender SDK
echo -e "${YELLOW}Building Sender SDK...${NC}"
./gradlew :$SENDER_SDK_MODULE:assembleRelease
if [ $? -eq 0 ]; then
    echo -e "${GREEN}✓ Sender SDK build successful${NC}"
    
    # Copy AAR file
    SENDER_AAR_SRC="$SENDER_SDK_MODULE/build/outputs/aar/$SENDER_SDK_MODULE-release.aar"
    SENDER_AAR_DEST="$OUTPUT_DIR/sender-sdk-$VERSION.aar"
    
    if [ -f "$SENDER_AAR_SRC" ]; then
        cp "$SENDER_AAR_SRC" "$SENDER_AAR_DEST"
        echo -e "${GREEN}✓ Sender SDK AAR copied to: $SENDER_AAR_DEST${NC}"
        
        # Calculate MD5
        if command -v md5sum &> /dev/null; then
            MD5=$(md5sum "$SENDER_AAR_DEST" | awk '{print $1}')
            echo -e "${GREEN}  MD5: $MD5${NC}"
            echo "$MD5" > "$SENDER_AAR_DEST.md5"
        fi
        
        # Get file size
        SIZE=$(du -h "$SENDER_AAR_DEST" | cut -f1)
        echo -e "${GREEN}  Size: $SIZE${NC}"
    else
        echo -e "${RED}✗ Sender SDK AAR not found${NC}"
        exit 1
    fi
else
    echo -e "${RED}✗ Sender SDK build failed${NC}"
    exit 1
fi
echo ""

# Build Receiver SDK
echo -e "${YELLOW}Building Receiver SDK...${NC}"
./gradlew :$RECEIVER_SDK_MODULE:assembleRelease
if [ $? -eq 0 ]; then
    echo -e "${GREEN}✓ Receiver SDK build successful${NC}"
    
    # Copy AAR file
    RECEIVER_AAR_SRC="$RECEIVER_SDK_MODULE/build/outputs/aar/$RECEIVER_SDK_MODULE-release.aar"
    RECEIVER_AAR_DEST="$OUTPUT_DIR/receiver-sdk-$VERSION.aar"
    
    if [ -f "$RECEIVER_AAR_SRC" ]; then
        cp "$RECEIVER_AAR_SRC" "$RECEIVER_AAR_DEST"
        echo -e "${GREEN}✓ Receiver SDK AAR copied to: $RECEIVER_AAR_DEST${NC}"
        
        # Calculate MD5
        if command -v md5sum &> /dev/null; then
            MD5=$(md5sum "$RECEIVER_AAR_DEST" | awk '{print $1}')
            echo -e "${GREEN}  MD5: $MD5${NC}"
            echo "$MD5" > "$RECEIVER_AAR_DEST.md5"
        fi
        
        # Get file size
        SIZE=$(du -h "$RECEIVER_AAR_DEST" | cut -f1)
        echo -e "${GREEN}  Size: $SIZE${NC}"
    else
        echo -e "${RED}✗ Receiver SDK AAR not found${NC}"
        exit 1
    fi
else
    echo -e "${RED}✗ Receiver SDK build failed${NC}"
    exit 1
fi
echo ""

# Build Demo App
echo -e "${YELLOW}Building Demo App...${NC}"
./gradlew :$DEMO_APP_MODULE:assembleDebug
if [ $? -eq 0 ]; then
    echo -e "${GREEN}✓ Demo App build successful${NC}"
    
    # Copy APK file
    DEMO_APK_SRC="$DEMO_APP_MODULE/build/outputs/apk/debug/$DEMO_APP_MODULE-debug.apk"
    DEMO_APK_DEST="$OUTPUT_DIR/demo-app-$VERSION.apk"
    
    if [ -f "$DEMO_APK_SRC" ]; then
        cp "$DEMO_APK_SRC" "$DEMO_APK_DEST"
        echo -e "${GREEN}✓ Demo App APK copied to: $DEMO_APK_DEST${NC}"
        
        # Calculate MD5
        if command -v md5sum &> /dev/null; then
            MD5=$(md5sum "$DEMO_APK_DEST" | awk '{print $1}')
            echo -e "${GREEN}  MD5: $MD5${NC}"
            echo "$MD5" > "$DEMO_APK_DEST.md5"
        fi
        
        # Get file size
        SIZE=$(du -h "$DEMO_APK_DEST" | cut -f1)
        echo -e "${GREEN}  Size: $SIZE${NC}"
    else
        echo -e "${RED}✗ Demo App APK not found${NC}"
        exit 1
    fi
else
    echo -e "${RED}✗ Demo App build failed${NC}"
    exit 1
fi
echo ""

# Copy documentation
echo -e "${YELLOW}Copying documentation...${NC}"
mkdir -p "$OUTPUT_DIR/docs"
cp sender-sdk/README.md "$OUTPUT_DIR/docs/SENDER_SDK_README.md"
cp receiver-sdk/README.md "$OUTPUT_DIR/docs/RECEIVER_SDK_README.md"
cp docs/API_REFERENCE.md "$OUTPUT_DIR/docs/"
cp docs/FAQ.md "$OUTPUT_DIR/docs/"
cp demo-app/INTEGRATION_GUIDE.md "$OUTPUT_DIR/docs/"
cp RELEASE_NOTES.md "$OUTPUT_DIR/"
echo -e "${GREEN}✓ Documentation copied${NC}"
echo ""

# Copy example code
echo -e "${YELLOW}Copying example code...${NC}"
mkdir -p "$OUTPUT_DIR/examples"
cp -r demo-app/src/main/java "$OUTPUT_DIR/examples/"
cp -r demo-app/src/main/res "$OUTPUT_DIR/examples/"
cp demo-app/src/main/AndroidManifest.xml "$OUTPUT_DIR/examples/"
echo -e "${GREEN}✓ Example code copied${NC}"
echo ""

# Create release package
echo -e "${YELLOW}Creating release package...${NC}"
cd "$OUTPUT_DIR"
PACKAGE_NAME="motor-sdk-$VERSION.zip"
zip -r "$PACKAGE_NAME" . -x "*.zip"
if [ $? -eq 0 ]; then
    echo -e "${GREEN}✓ Release package created: $PACKAGE_NAME${NC}"
    
    # Calculate MD5
    if command -v md5sum &> /dev/null; then
        MD5=$(md5sum "$PACKAGE_NAME" | awk '{print $1}')
        echo -e "${GREEN}  MD5: $MD5${NC}"
        echo "$MD5" > "$PACKAGE_NAME.md5"
    fi
    
    # Get file size
    SIZE=$(du -h "$PACKAGE_NAME" | cut -f1)
    echo -e "${GREEN}  Size: $SIZE${NC}"
else
    echo -e "${RED}✗ Failed to create release package${NC}"
    exit 1
fi
cd ..
echo ""

# Generate release summary
echo -e "${YELLOW}Generating release summary...${NC}"
cat > "$OUTPUT_DIR/RELEASE_SUMMARY.txt" << EOF
Motor SDK Release Summary
=========================

Version: $VERSION
Date: $(date +%Y-%m-%d)
Build: $(date +%Y%m%d%H%M%S)

Files:
------
1. sender-sdk-$VERSION.aar
   - Sender SDK library for Android phones
   - Size: $(du -h "$OUTPUT_DIR/sender-sdk-$VERSION.aar" | cut -f1)
   - MD5: $(cat "$OUTPUT_DIR/sender-sdk-$VERSION.aar.md5" 2>/dev/null || echo "N/A")

2. receiver-sdk-$VERSION.aar
   - Receiver SDK library for motorcycle instruments
   - Size: $(du -h "$OUTPUT_DIR/receiver-sdk-$VERSION.aar" | cut -f1)
   - MD5: $(cat "$OUTPUT_DIR/receiver-sdk-$VERSION.aar.md5" 2>/dev/null || echo "N/A")

3. demo-app-$VERSION.apk
   - Demo application showcasing SDK features
   - Size: $(du -h "$OUTPUT_DIR/demo-app-$VERSION.apk" | cut -f1)
   - MD5: $(cat "$OUTPUT_DIR/demo-app-$VERSION.apk.md5" 2>/dev/null || echo "N/A")

4. motor-sdk-$VERSION.zip
   - Complete release package including SDKs, docs, and examples
   - Size: $(du -h "$OUTPUT_DIR/motor-sdk-$VERSION.zip" | cut -f1)
   - MD5: $(cat "$OUTPUT_DIR/motor-sdk-$VERSION.zip.md5" 2>/dev/null || echo "N/A")

Documentation:
--------------
- SENDER_SDK_README.md: Sender SDK integration guide
- RECEIVER_SDK_README.md: Receiver SDK integration guide
- API_REFERENCE.md: Complete API reference
- FAQ.md: Frequently asked questions
- INTEGRATION_GUIDE.md: Integration guide with examples
- RELEASE_NOTES.md: Release notes and changelog

Examples:
---------
- Complete Demo App source code
- Integration examples
- UI layouts and resources

Installation:
-------------
1. Extract motor-sdk-$VERSION.zip
2. Copy sender-sdk-$VERSION.aar to your project's libs folder
3. Add dependency in build.gradle.kts:
   implementation(files("libs/sender-sdk-$VERSION.aar"))
4. Follow the integration guide in docs/

Support:
--------
- Documentation: See docs/ folder
- Issues: Submit to project repository
- Email: [support email]

EOF

echo -e "${GREEN}✓ Release summary generated${NC}"
echo ""

# Print summary
echo "========================================="
echo -e "${GREEN}Build completed successfully!${NC}"
echo "========================================="
echo ""
echo "Release files:"
echo "  - $OUTPUT_DIR/sender-sdk-$VERSION.aar"
echo "  - $OUTPUT_DIR/receiver-sdk-$VERSION.aar"
echo "  - $OUTPUT_DIR/demo-app-$VERSION.apk"
echo "  - $OUTPUT_DIR/motor-sdk-$VERSION.zip"
echo ""
echo "Documentation:"
echo "  - $OUTPUT_DIR/docs/"
echo ""
echo "Examples:"
echo "  - $OUTPUT_DIR/examples/"
echo ""
echo "Release summary:"
echo "  - $OUTPUT_DIR/RELEASE_SUMMARY.txt"
echo ""
echo -e "${GREEN}All files are ready for distribution!${NC}"
echo ""
